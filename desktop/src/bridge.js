'use strict';
// پل محلی (۱۲۷.۰.۰.۱): یک پورت که هم SOCKS5 (بدون رمز) و هم HTTP/HTTPS پراکسی می‌فهمد
// و هر اتصال را با رمز کد ۸ رقمی به گوشی/کامپیوتر میزبان می‌رساند. این همان کاری است که روی موبایل tun انجام می‌دهد.
const net = require('net');
const dgram = require('dgram');
const { EventEmitter } = require('events');
const { dialVia, udpAssociateVia, makeReader } = require('./dial');

class Bridge extends EventEmitter {
  /** @param {{upstream:{type:'socks5',host:string,port:number,user:string,pass:string}, port:number}} o */
  constructor(o) {
    super();
    this.upstream = o.upstream; this.port = o.port;
    this.up = 0; this.down = 0;
    this.open = new Set();
    this.server = null;
  }

  start() {
    return new Promise((resolve, reject) => {
      const s = net.createServer((c) => this._accept(c));
      const tryListen = (port, retry) => {
        s.once('error', (e) => {
          if (e.code === 'EADDRINUSE' && retry) return tryListen(0, false);   // پورت پر بود ⇒ پورت آزاد دلخواه
          reject(e);
        });
        s.listen({ port, host: '127.0.0.1' }, () => { s.removeAllListeners('error'); s.on('error', () => {}); this.port = s.address().port; resolve(this.port); });
      };
      this.server = s; tryListen(this.port, true);
    });
  }

  stop() {
    try { this.server && this.server.close(); } catch {}
    for (const c of this.open) { try { c.destroy(); } catch {} }
    this.open.clear();
  }

  _track(s) { this.open.add(s); s.once('close', () => this.open.delete(s)); s.on('error', () => {}); return s; }

  async _accept(c) {
    this._track(c); c.setNoDelay(true);
    try {
      const rd = makeReader(c);
      const first = await rd.read(1);
      if (first[0] === 5) await this._socks(c, rd);
      else await this._http(c, rd, first);
    } catch { c.destroy(); }
  }

  /* ───────── SOCKS5 (بدون رمز، فقط محلی) ───────── */
  async _socks(c, rd) {
    const nm = (await rd.read(1))[0]; await rd.read(nm);
    c.write(Buffer.from([5, 0]));
    await rd.read(1);
    const cmd = (await rd.read(1))[0]; await rd.read(1);
    const at = (await rd.read(1))[0];
    let host;
    if (at === 1) host = [...(await rd.read(4))].join('.');
    else if (at === 3) { const l = (await rd.read(1))[0]; host = (await rd.read(l)).toString(); }
    else if (at === 4) { const b = await rd.read(16); const g = []; for (let i = 0; i < 16; i += 2) g.push(b.readUInt16BE(i).toString(16)); host = g.join(':'); }
    else throw new Error('atyp');
    const port = (await rd.read(2)).readUInt16BE(0);
    if (cmd === 1) {
      let r;
      try { r = await dialVia(this.upstream, host, port, 12000); } catch { c.write(Buffer.from([5, 4, 0, 1, 0, 0, 0, 0, 0, 0])); return c.end(); }
      c.write(Buffer.from([5, 0, 0, 1, 127, 0, 0, 1, 0, 0]));
      this._pipe(c, rd, r);
    } else if (cmd === 3) await this._udp(c, rd);
    else { c.write(Buffer.from([5, 7, 0, 1, 0, 0, 0, 0, 0, 0])); c.end(); }
  }

  _pipe(c, rd, r) {
    const remote = this._track(r.sock);
    const pre = rd.rest();
    if (pre.length) { remote.write(pre); this.up += pre.length; }
    if (r.leftover && r.leftover.length) { c.write(r.leftover); this.down += r.leftover.length; }
    c.on('data', (d) => { this.up += d.length; });
    remote.on('data', (d) => { this.down += d.length; });
    c.pipe(remote); remote.pipe(c);
    const end = () => { c.destroy(); remote.destroy(); };
    c.once('close', end); remote.once('close', end);
  }

  async _udp(c, rd) {
    let ua;
    try { ua = await udpAssociateVia(this.upstream); } catch { c.write(Buffer.from([5, 7, 0, 1, 0, 0, 0, 0, 0, 0])); return c.end(); }
    this._track(ua.control);
    const local = dgram.createSocket('udp4');
    await new Promise((res) => local.bind(0, '127.0.0.1', res));
    local.on('error', () => {});
    c.write(Buffer.concat([Buffer.from([5, 0, 0, 1, 127, 0, 0, 1]), Buffer.from([local.address().port >> 8, local.address().port & 255])]));
    let client = null;
    local.on('message', (d, r) => {
      if (r.address === ua.relayHost && r.port === ua.relayPort) {         // پاسخ از میزبان ⇒ برگرد به برنامه
        if (client) { local.send(d, client.port, client.address); this.down += d.length; }
      } else {                                                              // بسته‌ی برنامه ⇒ بفرست به میزبان
        client = { address: r.address, port: r.port };
        local.send(d, ua.relayPort, ua.relayHost); this.up += d.length;
      }
    });
    rd.rest(); c.resume();
    const stop = () => { try { local.close(); } catch {} ua.control.destroy(); c.destroy(); };
    c.once('close', stop); ua.control.once('close', stop);
  }

  /* ───────── HTTP / HTTPS پراکسی ───────── */
  async _http(c, rd, first) {
    let head = first.toString('latin1');
    while (!head.includes('\r\n\r\n')) {
      head += (await rd.read(1)).toString('latin1');
      if (head.length > 65536) throw new Error('head too big');
    }
    const [reqLine] = head.split('\r\n');
    const m = /^([A-Z]+)\s+(\S+)\s+(HTTP\/1\.[01])$/.exec(reqLine);
    if (!m) throw new Error('bad request');
    const [, method, target, ver] = m;

    if (method === 'CONNECT') {
      const i = target.lastIndexOf(':');
      const host = target.slice(0, i).replace(/^\[|\]$/g, ''), port = parseInt(target.slice(i + 1), 10) || 443;
      let r;
      try { r = await dialVia(this.upstream, host, port, 12000); } catch { c.write(`${ver} 502 Bad Gateway\r\n\r\n`); return c.end(); }
      c.write(`${ver} 200 Connection Established\r\n\r\n`);
      this._pipe(c, rd, r);
      return;
    }
    // HTTP ساده با آدرس مطلق
    let u;
    try { u = new URL(target); } catch { c.write(`${ver} 400 Bad Request\r\n\r\n`); return c.end(); }
    const port = parseInt(u.port, 10) || 80;
    let r;
    try { r = await dialVia(this.upstream, u.hostname.replace(/^\[|\]$/g, ''), port, 12000); } catch { c.write(`${ver} 502 Bad Gateway\r\n\r\n`); return c.end(); }
    const lines = head.split('\r\n').slice(1, -2).filter((l) => !/^proxy-connection:/i.test(l) && !/^connection:/i.test(l));
    const out = `${method} ${u.pathname}${u.search} ${ver}\r\n${lines.join('\r\n')}\r\nConnection: close\r\n\r\n`;
    r.sock.write(out); this.up += out.length;
    this._pipe(c, rd, r);
  }
}

module.exports = { Bridge };
