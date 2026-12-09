'use strict';
// معادل HostService.kt: سرور SOCKS5 را اجرا می‌کند و هر ثانیه وضعیت واقعی (شبکه، VPN، دستگاه‌ها، ترافیک) را می‌سازد.
const { EventEmitter } = require('events');
const crypto = require('crypto');
const net = require('net');
const Pairing = require('./pairing');
const { Socks5Server } = require('./socks5-server');
const defaultOs = require('./osnet');
const defaultDiscovery = require('./discovery');

class HostService extends EventEmitter {
  constructor({ prefs, os = defaultOs, discovery = defaultDiscovery }) {
    super();
    this.prefs = prefs; this.os = os; this.discovery = discovery; this.responder = null;
    this.server = null; this.timer = null; this.busy = false;
    this.local = null;            // هات‌اسپات ساخته‌شده توسط خود برنامه { ssid, psk }
    this.localFailed = false; this.localStarting = false;
    this.upstreamOk = false; this.upstreamT = 0;
    this._pending = null;
    this.state = this._blank();
  }

  _blank() {
    return {
      running: false, clients: 0, devices: [], up: 0, down: 0, error: null,
      ip: null, ssid: null, psk: null, ap: 'NONE', apFailed: false, vpn: false, vpnKind: 'none',
      iface: null, ifaceKind: null, port: 0, network: false, addrs: [], discoverable: false, pending: null, upstreamOn: false, upstreamOk: false, sysProxy: null
    };
  }

  upstream() {
    const u = this.prefs.get('upstream');
    return u && u.enabled && u.host && u.port ? { type: u.type, host: u.host, port: Number(u.port), user: u.user || undefined, pass: u.pass || undefined } : null;
  }

  async start() {
    await this._shutdown(true);
    const code = this.prefs.get('code'), port = Pairing.portFor(code);
    const srv = new Socks5Server({
      password: code, port, upstream: this.upstream(),
      gate: this.prefs.get('autoApprove') ? null : (ip, name) => this._ask(name)
    });
    try { await srv.start(); } catch (e) {
      this.state = { ...this._blank(), error: e.code === 'EADDRINUSE' ? 'PORT_BUSY' : (e.message || 'bind failed') };
      this.emit('state', this.state); return false;
    }
    this.server = srv;
    srv.on('device', (d) => this.emit('joined', d));
    // پاسخ‌گوی کشف خودکار: کامپیوتر/گیرنده‌ی دیگر فقط با کد، این میزبان را روی LAN، وای‌فای یا کابل پیدا می‌کند
    this.responder = new this.discovery.Responder({ getPort: () => port });
    const discoverable = await this.responder.start();
    this.state = { ...this._blank(), running: true, port, discoverable };
    await this._tick();
    this.timer = setInterval(() => this._tick().catch(() => {}), 1000);
    this.emit('state', this.state);
    return true;
  }

  async stop() { await this._shutdown(false); }

  async _shutdown(keepError) {
    if (this.timer) { clearInterval(this.timer); this.timer = null; }
    if (this.server) { this.server.stop(); this.server = null; }
    if (this.responder) { this.responder.stop(); this.responder = null; }
    if (this._pending) { this._pending.resolve('DENY'); this._pending = null; }
    if (this.local) { await this.os.stopHotspot(); this.local = null; }
    this.localFailed = false; this.localStarting = false;
    if (!(keepError && this.state.error)) this.state = this._blank();
    this.emit('state', this.state);
  }

  /** ارائه‌ی QR / کد */
  offer() {
    const s = this.state;
    return {
      ip: s.ip || (this.os.pickAddress(this.prefs.get('shareIface')) || {}).address || null,
      code: this.prefs.get('code'),
      ssid: s.ssid || this.prefs.get('apSsid') || null,
      psk: s.psk || this.prefs.get('apPsk') || null,
      name: this.os.deviceName()
    };
  }

  _ask(name) {
    if (this.prefs.isTrusted(name)) return Promise.resolve(true);
    return new Promise((resolve) => {
      const req = { name, canRemember: true };
      const t = setTimeout(() => this.answer('DENY'), 60000);
      this._pending = { req, resolve: (c) => { clearTimeout(t); if (c === 'ALWAYS') this.prefs.trust(name); resolve(c !== 'DENY'); } };
      this.emit('ask', req);
      this._tick().catch(() => {});
    });
  }

  /** پاسخ کاربر به درخواست اتصال: 'ONCE' | 'ALWAYS' | 'DENY' */
  answer(choice) {
    const p = this._pending; if (!p) return;
    this._pending = null; p.resolve(choice);
    this._tick().catch(() => {});
  }

  async _upstreamReachable(u) {
    if (Date.now() - this.upstreamT < 4000) return this.upstreamOk;
    this.upstreamT = Date.now();
    this.upstreamOk = await new Promise((res) => {
      const s = net.connect({ host: u.host, port: u.port });
      const f = (v) => { s.destroy(); res(v); };
      s.setTimeout(1200, () => f(false)); s.once('connect', () => f(true)); s.once('error', () => f(false));
    });
    return this.upstreamOk;
  }

  async _maybeCreateHotspot() {
    if (this.local || this.localFailed || this.localStarting || !this.prefs.get('autoHotspot') || !this.os.canCreateHotspot()) return;
    this.localStarting = true;
    const ssid = 'HotShare-' + crypto.randomBytes(2).toString('hex'), psk = crypto.randomBytes(5).toString('hex');
    const r = await this.os.createHotspot(ssid, psk);
    this.localStarting = false;
    if (r.ok) this.local = { ssid, psk }; else this.localFailed = true;
  }

  async _tick() {
    if (this.busy || !this.server) return; this.busy = true;
    try {
      const addrs = this.os.localAddresses();
      let pick = this.os.pickAddress(this.prefs.get('shareIface'), addrs);
      if (!pick && !this.local) await this._maybeCreateHotspot();
      if (this.local) pick = this.os.pickAddress('auto', this.os.localAddresses()) || pick;
      const up = this.upstream();
      const ifaceVpn = await this.os.isVpnActive();
      const upOk = up ? await this._upstreamReachable(up) : false;
      const ap = this.local ? 'LOCAL' : (pick && pick.kind === 'hotspot' ? 'SYSTEM' : 'NONE');
      let ssid = null, psk = null;
      if (ap === 'LOCAL') { ssid = this.local.ssid; psk = this.local.psk; }
      else {
        ssid = this.prefs.get('apSsid') || null; psk = this.prefs.get('apPsk') || null;
        if (!ssid && pick && pick.kind === 'wifi') ssid = await this.os.currentSsid();
      }
      const devices = this.server.clients();
      this.state = {
        ...this.state, running: true, clients: devices.length, devices, up: this.server.up, down: this.server.down,
        ip: pick ? pick.address : null, iface: pick ? pick.name : null, ifaceKind: pick ? pick.kind : null,
        addrs: addrs.filter((a) => a.kind !== 'vpn' && a.kind !== 'virtual').map((a) => ({ name: a.name, address: a.address, kind: a.kind })),
        ssid, psk, ap, apFailed: this.localFailed && ap === 'NONE', network: !!pick,
        vpn: up ? upOk : ifaceVpn, vpnKind: up ? (upOk ? 'proxy' : 'none') : (ifaceVpn ? 'tunnel' : 'none'),
        upstreamOn: !!up, upstreamOk: upOk, pending: this._pending ? this._pending.req : null
      };
      this.emit('state', this.state);
    } finally { this.busy = false; }
  }
}

module.exports = { HostService };
