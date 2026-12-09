'use strict';
// معادل Connector.kt برای کامپیوتر: میزبان را پیدا و بررسی می‌کند، (در صورت نیاز) به وای‌فای می‌رود،
// پل محلی را بالا می‌آورد و پراکسی سیستم را تنظیم می‌کند. مراحل و خطاها همان نسخه‌ی موبایل است.
const { EventEmitter } = require('events');
const Pairing = require('./pairing');
const { probe } = require('./socks5-probe');
const { Bridge } = require('./bridge');
const defaultOs = require('./osnet');
const defaultProxy = require('./sysproxy');
const defaultDiscovery = require('./discovery');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
class Cancel extends Error {}

class Connector extends EventEmitter {
  constructor({ prefs, os = defaultOs, sysproxy = defaultProxy, discovery = defaultDiscovery, saveBackup = () => {}, clearBackup = () => {} }) {
    super();
    this.prefs = prefs; this.os = os; this.sysproxy = sysproxy; this.discovery = discovery; this.saveBackup = saveBackup; this.clearBackup = clearBackup;
    this.deepT = 0;
    this.flow = { s: 'idle' };
    this.lastOffer = null; this.tok = 0; this.retryJoin = false;
    this.bridge = null; this.watch = null; this.proxyBackup = null;
  }

  _set(f) { this.flow = f; this.emit('flow', f); }
  isBusy() { return ['working', 'needwifi', 'done'].includes(this.flow.s); }
  stats() { return { up: this.bridge ? this.bridge.up : 0, down: this.bridge ? this.bridge.down : 0, port: this.bridge ? this.bridge.port : 0 }; }
  reset() { if (this.flow.s === 'failed') this._set({ s: 'idle' }); }
  retryWifiJoin() { this.retryJoin = true; }

  connectOffer(o) { return this._begin(o.name, (tok) => this._pipeline(o, tok)); }
  connectCode(code, ip) { return this._begin(null, (tok) => this._pipeline({ ip: ip || null, code, ssid: null, psk: null, name: null }, tok)); }

  async cancel() { this.tok++; await this._teardown(); this._set({ s: 'idle' }); }
  disconnect() { return this.cancel(); }

  async _begin(host, fn) {
    await this._teardown();
    const tok = ++this.tok; this.retryJoin = false; this.deepT = 0;
    this._set({ s: 'working', stage: 'WIFI', host });
    try { await fn(tok); } catch (e) { if (!(e instanceof Cancel) && tok === this.tok) this._fail('UNREACHABLE'); }
  }

  async _teardown() {
    if (this.watch) { clearInterval(this.watch); this.watch = null; }
    if (this.bridge) { this.bridge.stop(); this.bridge = null; }
    await this.restoreProxy();
  }

  async restoreProxy() {
    if (this.proxyBackup) { await this.sysproxy.restore(this.proxyBackup); this.proxyBackup = null; this.clearBackup(); }
  }

  async _fail(error) { await this._teardown(); this._set({ s: 'failed', error }); }

  onNetwork() { return this.os.localAddresses().some((a) => a.kind !== 'vpn' && a.kind !== 'virtual'); }

  async _probeList(cands, o, port, user) {
    const all = await Promise.all(cands.map((ip) => probe(ip, port, o.code, user, 2500).then((res) => ({ ip, res }))));
    return all.find((x) => x.res === 'OK') || all.find((x) => x.res === 'WRONG_CODE') || { ip: cands[0] || null, res: 'UNREACHABLE' };
  }

  /**
   * آدرس میزبان: ۱) همان که در QR/لینک بود یا دروازه‌ی شبکه (هات‌اسپات گوشی / USB گوشی)
   * ۲) اگر پیدا نشد: کشف UDP روی همه‌ی کارت‌ها (کامپیوتر دیگر روی LAN / وای‌فای / کابل مستقیم)
   * ۳) و بعد اسکن /24 هر کارت برای میزبان‌هایی که UDP ندارند (گوشی روی همان مودم یا USB).
   * کشف عمیق حداکثر هر ۱۲ ثانیه یک‌بار اجرا می‌شود تا حلقه‌ی انتظار شبکه را سنگین نکند.
   */
  async _probeHost(o, port, user, tries, alive) {
    let r = { ip: null, res: 'UNREACHABLE' };
    for (let i = 0; i < tries; i++) {
      if (!alive()) throw new Cancel();
      const cands = o.ip ? [o.ip] : await this.os.gateways();
      r = await this._probeList(cands, o, port, user);
      if (r.res === 'UNREACHABLE' && Date.now() - this.deepT > 12000) {
        this.deepT = Date.now();
        const locals = this.os.localAddresses();
        const found = (await this.discovery.discover({ port, locals })).filter((ip) => !cands.includes(ip));
        if (!alive()) throw new Cancel();
        if (found.length) r = await this._probeList(found, o, port, user);
        if (r.res === 'UNREACHABLE') {
          const hit = await this.discovery.scan({ locals, port, code: o.code, user, alive });
          if (hit) r = hit;
        }
      }
      if (r.res !== 'UNREACHABLE') return r;
      if (i < tries - 1) await sleep(800);
    }
    return r;
  }

  async _pipeline(offer, tok) {
    const alive = () => tok === this.tok;
    this.lastOffer = offer;
    const host = offer.name, port = Pairing.portFor(offer.code);
    const user = Pairing.userFor(this.os.deviceName());
    const expected = (offer.ssid || '').trim() || null;
    const hasKey = !!expected && !!offer.psk;
    let ip = null, res = 'UNREACHABLE', reason = 'NOT_CONNECTED', autoTried = false;

    const tryCurrent = async (tries, stage) => {
      if (!this.onNetwork()) return false;
      const cur = await this.os.currentSsid();
      if (expected && cur && cur !== expected) { reason = 'WRONG_NETWORK'; return false; }
      if (stage) this._set({ s: 'working', stage: 'VERIFY', host });
      const r = await this._probeHost(offer, port, user, tries, alive);
      ip = r.ip; res = r.res;
      if (res === 'UNREACHABLE') { reason = 'NOT_HOST'; return false; }
      return true;
    };

    // ۱) همین الان روی شبکه‌ی میزبان هستیم؟
    if (!(await tryCurrent(3, true)) && !this.onNetwork()) reason = 'NOT_CONNECTED';

    // ۲) نه: اگر نام و رمز را داریم خودکار وصل شو، وگرنه راهنما نشان بده و منتظر بمان
    while (res === 'UNREACHABLE') {
      if (!alive()) throw new Cancel();
      if (hasKey && !autoTried) {
        autoTried = true;
        this._set({ s: 'working', stage: 'WIFI', host });
        const ok = await this.os.wifiConnect(expected, offer.psk);
        if (!alive()) throw new Cancel();
        if (ok) {
          for (let i = 0; i < 25 && alive(); i++) { if (this.onNetwork() && (await this.os.currentSsid()) === expected) break; await sleep(500); }
          this._set({ s: 'working', stage: 'VERIFY', host });
          const r = await this._probeHost(offer, port, user, 4, alive);
          if (r.res !== 'UNREACHABLE') { ip = r.ip; res = r.res; break; }
          reason = 'NOT_HOST';
        } else reason = 'JOIN_FAILED';
      }
      let need = { s: 'needwifi', expected, psk: offer.psk || null, reason, current: await this.os.currentSsid(), host, hasKey: !!offer.psk };
      this._set(need);
      while (res === 'UNREACHABLE') {
        await sleep(1500);
        if (!alive()) throw new Cancel();
        if (this.retryJoin) { this.retryJoin = false; autoTried = false; break; }
        const cur = this.onNetwork() ? await this.os.currentSsid() : null;
        if (cur !== need.current) { need = { ...need, current: cur }; this._set(need); }
        if (this.onNetwork() && expected && cur && cur !== expected && reason !== 'WRONG_NETWORK') {
          reason = 'WRONG_NETWORK'; need = { ...need, reason }; this._set(need);       // به وای‌فای دیگری وصل شده
        }
        if (this.onNetwork() && (!expected || !cur || cur === expected)) {
          const saved = reason;
          if (await tryCurrent(1, false)) break;
          reason = saved;
          if (need.reason !== reason) { need = { ...need, reason }; this._set(need); }
        }
      }
    }
    if (res === 'WRONG_CODE') return this._fail('WRONG_CODE');
    if (res === 'UNREACHABLE') return this._fail('UNREACHABLE');

    // ۳) تونل: پل محلی + پراکسی سیستم
    this._set({ s: 'working', stage: 'TUNNEL', host });
    const bridge = new Bridge({ upstream: { type: 'socks5', host: ip, port, user, pass: offer.code }, port: Number.isFinite(Number(this.prefs.get('localPort'))) ? Number(this.prefs.get('localPort')) : 18080 });
    try { await bridge.start(); } catch { return this._fail('ENGINE'); }
    if (!alive()) { bridge.stop(); throw new Cancel(); }
    this.bridge = bridge;
    let proxySet = false, proxyManual = false;
    if (this.prefs.get('setSystemProxy')) {
      const r = await this.sysproxy.apply('127.0.0.1', bridge.port);
      if (r.ok) { proxySet = true; this.proxyBackup = r.backup; this.saveBackup(r.backup); } else proxyManual = true;
    }
    this._set({ s: 'done', host, since: Date.now(), port: bridge.port, proxySet, proxyManual });

    // نگهبان: وای‌فای هنوز هست؟ میزبان هنوز اشتراک می‌دهد؟ کد عوض نشده؟
    let misses = 0, netMisses = 0, busy = false;
    this.watch = setInterval(async () => {
      if (busy || !alive()) return; busy = true;
      try {
        const netUp = this.onNetwork();
        netMisses = netUp ? 0 : netMisses + 1;
        if (netMisses >= 2) return this._fail('WIFI_LOST');
        const r = await probe(ip, port, offer.code, user, 2500);
        if (!alive()) return;
        if (r === 'OK') misses = 0; else if (r === 'WRONG_CODE') return this._fail('WRONG_CODE'); else misses++;
        if (misses >= 3) return this._fail(netUp ? 'HOST_STOPPED' : 'WIFI_LOST');
      } finally { busy = false; }
    }, 2000);
  }
}

module.exports = { Connector };
