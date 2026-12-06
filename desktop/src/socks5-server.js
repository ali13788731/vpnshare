'use strict';
// سرور SOCKS5 با رمز (RFC 1929) — معادل Socks5Server.kt. رمز = کد ۸ رقمی، نام کاربری = نام دستگاه گیرنده.
// پشتیبانی از CONNECT و UDP ASSOCIATE؛ ۵ رمز اشتباه ⇒ یک دقیقه بلاک آی‌پی.
const net = require('net');
const dgram = require('dgram');
const dns = require('dns');
const crypto = require('crypto');
const { EventEmitter } = require('events');
const { Pairing } = { Pairing: require('./pairing') };
const { connectTcp, makeReader, dialVia, stripV6 } = require('./dial');

class Socks5Server extends EventEmitter {
  /**
   * @param {{password:string, port:number, upstream?:object|null, gate?:(ip:string,name:string)=>Promise<boolean>}} o
   */
  constructor(o) {
    super();
    this.password = o.password; this.port = o.port;
    this.upstream = o.upstream || null;       // { type:'socks5'|'http', host, port, user?, pass? }
    this.gate = o.gate || null;               // تأیید دستگاه جدید (اختیاری)
    this.up = 0; this.down = 0;
    this.recs = new Map();                    // ip -> { name, since, last, active, decision }
    this.fails = new Map();                   // ip -> { n, until }
    this.denied = new Map();                  // ip -> until
    this.open = new Set();
    this.server = null;
  }

  clients() {
    const t = Date.now();
    for (const [ip, r] of this.recs) if (r.active === 0 && t - r.last > 30000) this.recs.delete(ip);
    return [...this.recs.entries()]
      .filter(([, r]) => r.active > 0 || t - r.last < 9000)
      .map(([ip, r]) => ({ ip, name: r.name, since: r.since, active: r.active, approved: r.decision === true }))
      .sort((a, b) => a.since - b.since);
  }

  start() {
    return new Promise((resolve, reject) => {
      const s = net.createServer((c) => this._accept(c));
      s.once('error', reject);
      s.listen({ port: this.port, host: '0.0.0.0', exclusive: true }, () => { s.removeListener('error', reject); s.on('error', () => {}); resolve(); });
      this.server = s;
    });
  }

  stop() {
    try { this.server && this.server.close(); } catch {}
    for (const c of this.open) { try { c.destroy(); } catch {} }
    this.open.clear();
  }

  kick(ip) { // قطع همه‌ی اتصال‌های یک دستگاه
    for (const c of this.open) if (c.__ip === ip) { try { c.destroy(); } catch {} }
  }

  _locked(ip) { const f = this.fails.get(ip); return !!f && f.until > Date.now(); }
  _fail(ip) {
    const n = ((this.fails.get(ip) || {}).n || 0) + 1;
    this.fails.set(ip, n >= 5 ? { n: 0, until: Date.now() + 60000 } : { n, until: 0 });
  }

  _track(s) { this.open.add(s); const rm = () => this.open.delete(s); s.once('close', rm); return s; }

  async _accept(c) {
    this._track(c);
    c.on('error', () => {});
    try { await this._handle(c); } catch { try { c.destroy(); } catch {} }
  }

  _reply(o, code, addr = Buffer.alloc(4), port = 0) {
    if (!o.destroyed) o.write(Buffer.concat([Buffer.from([5, code, 0, 1]), addr, Buffer.from([port >> 8, port & 255])]));
  }

  async _handle(c) {
    c.setNoDelay(true);
    const ip = stripV6(c.remoteAddress || '');
    c.__ip = ip;
    if (!ip || this._locked(ip)) return c.destroy();
    c.setTimeout(15000, () => c.destroy());
    const rd = makeReader(c);

    if ((await rd.read(1))[0] !== 5) return c.destroy();
    const nm = (await rd.read(1))[0];
    const methods = await rd.read(nm);
    if (!methods.includes(2)) { c.write(Buffer.from([5, 0xff])); return c.end(); }
    c.write(Buffer.from([5, 2]));

    if ((await rd.read(1))[0] !== 1) return c.destroy();
    const ul = (await rd.read(1))[0];
    const user = (await rd.read(ul)).toString('utf8');
    const pl = (await rd.read(1))[0];
    const pw = await rd.read(pl);
    const want = Buffer.from(this.password);
    if (pw.length !== want.length || !crypto.timingSafeEqual(pw, want)) {
      c.write(Buffer.from([1, 1])); this._fail(ip); return c.end();
    }
    this.fails.delete(ip);
    c.write(Buffer.from([1, 0]));

    const name = Pairing.nameFromUser(user);
    const t0 = Date.now();
    let rec = this.recs.get(ip);
    if (!rec) {
      rec = { name: name || ip, since: t0, last: 0, active: 0, decision: this.gate ? null : true };
      this.recs.set(ip, rec);
      this.emit('device', { ip, name: rec.name });
    }
    if (name) rec.name = name;
    rec.last = t0; rec.active++;
    const done = () => { rec.active--; rec.last = Date.now(); };
    try {
      await rd.read(1);                                  // VER
      const cmd = (await rd.read(1))[0];
      await rd.read(1);                                  // RSV
      const host = await this._readAddr(rd);
      const dport = (await rd.read(2)).readUInt16BE(0);
      c.setTimeout(0);

      // دستگاه جدید باید تأیید شود (اگر تنظیمات بخواهد). تا پاسخ، درخواست‌ها نگه داشته می‌شوند.
      if (rec.decision === null) {
        if (!rec.pending) rec.pending = this.gate(ip, rec.name).then((ok) => { rec.decision = !!ok; if (!ok) this.denied.set(ip, Date.now() + 600000); return rec.decision; }).catch(() => (rec.decision = false));
        await rec.pending;
      }
      if ((this.denied.get(ip) || 0) > Date.now() || rec.decision === false) { this._reply(c, 2); return c.end(); }

      if (cmd === 1) await this._tcp(c, rd, host, dport);
      else if (cmd === 3) await this._udp(c, ip, rd);
      else { this._reply(c, 7); c.end(); }
    } finally { done(); }
  }

  async _readAddr(rd) {
    const t = (await rd.read(1))[0];
    if (t === 1) return [...(await rd.read(4))].join('.');
    if (t === 3) { const l = (await rd.read(1))[0]; return (await rd.read(l)).toString('utf8'); }
    if (t === 4) { const b = await rd.read(16); const g = []; for (let i = 0; i < 16; i += 2) g.push(b.readUInt16BE(i).toString(16)); return g.join(':'); }
    throw new Error('bad atyp');
  }

  async _tcp(c, rd, host, port) {
    let remote, leftover = Buffer.alloc(0);
    try {
      if (this.upstream) ({ sock: remote, leftover } = await dialVia(this.upstream, host, port));
      else remote = await connectTcp(host, port, 10000);
    } catch { this._reply(c, 4); return c.end(); }
    this._track(remote); remote.on('error', () => {});
    this._reply(c, 0);
    const pre = rd.rest();
    if (pre.length) { remote.write(pre); this.up += pre.length; }
    if (leftover.length) { c.write(leftover); this.down += leftover.length; }
    c.on('data', (d) => { this.up += d.length; });
    remote.on('data', (d) => { this.down += d.length; });
    c.pipe(remote); remote.pipe(c);
    const end = () => { c.destroy(); remote.destroy(); };
    c.once('close', end); remote.once('close', end);
    await new Promise((r) => c.once('close', r));
  }

  async _udp(c, clientIp, rd) {
    if (this.upstream) { this._reply(c, 7); return c.end(); }   // UDP از پراکسی بالادستی عبور نمی‌کند؛ برنامه‌ها به TCP برمی‌گردند
    const relay = dgram.createSocket('udp4');
    const handle = { destroy: () => { try { relay.close(); } catch {} }, once() {} };
    this.open.add(handle);
    await new Promise((res, rej) => { relay.once('error', rej); relay.bind(0, '0.0.0.0', res); });
    relay.on('error', () => {});
    const local = net.isIPv4(stripV6(c.localAddress || '')) ? Buffer.from(stripV6(c.localAddress).split('.').map(Number)) : Buffer.alloc(4);
    this._reply(c, 0, local, relay.address().port);
    let client = null;
    relay.on('message', (d, r) => {
      // بسته‌ی کلاینت: از همان آی‌پی و (پس از اولین بسته) همان پورت
      if (stripV6(r.address) === clientIp && (!client || client.port === r.port)) {
        if (!client) client = { address: r.address, port: r.port };
        if (d.length < 10 || d[2] !== 0) return;                // FRAG ≠ 0 پشتیبانی نمی‌شود
        let pos = 3; const atyp = d[pos++]; let host;
        if (atyp === 1) { host = [...d.subarray(pos, pos + 4)].join('.'); pos += 4; }
        else if (atyp === 3) { const l = d[pos]; host = d.subarray(pos + 1, pos + 1 + l).toString(); pos += 1 + l; }
        else if (atyp === 4) { const g = []; for (let i = 0; i < 16; i += 2) g.push(d.readUInt16BE(pos + i).toString(16)); host = g.join(':'); pos += 16; }
        else return;
        const dport = d.readUInt16BE(pos); pos += 2;
        const payload = d.subarray(pos);
        dns.lookup(host, { family: 4 }, (err, addr) => {
          if (err) return;
          relay.send(payload, dport, addr); this.up += payload.length;
        });
      } else if (client) {
        const src = Buffer.from(stripV6(r.address).split('.').map(Number));
        const out = Buffer.concat([Buffer.from([0, 0, 0, 1]), src, Buffer.from([r.port >> 8, r.port & 255]), d]);
        relay.send(out, client.port, client.address); this.down += d.length;
      }
    });
    // تا وقتی اتصال TCP کنترلی باز است، UDP هم زنده است
    rd.rest(); c.resume();
    await new Promise((r) => { c.once('close', r); c.once('error', r); });
    this.open.delete(handle);
    try { relay.close(); } catch {}
  }
}

module.exports = { Socks5Server };
