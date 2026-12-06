'use strict';
// اتصال خروجی: مستقیم، یا از طریق پراکسی بالادستی (SOCKS5 با/بدون رمز یا HTTP CONNECT).
const net = require('net');

const stripV6 = (a) => (a && a.startsWith('::ffff:') ? a.slice(7) : a);

function connectTcp(host, port, timeout = 10000) {
  return new Promise((resolve, reject) => {
    const s = net.connect({ host, port });
    const t = setTimeout(() => { s.destroy(); reject(new Error('timeout')); }, timeout);
    s.once('connect', () => { clearTimeout(t); s.setNoDelay(true); resolve(s); });
    s.once('error', (e) => { clearTimeout(t); reject(e); });
  });
}

/** خواندن بایت‌به‌بایت از سوکت (برای دست‌دهی‌ها) */
function makeReader(sock) {
  let buf = Buffer.alloc(0), pending = null, ended = false;
  const tick = () => {
    if (!pending) return;
    if (buf.length >= pending.n) {
      const out = buf.subarray(0, pending.n); buf = buf.subarray(pending.n);
      const p = pending; pending = null; p.res(out);
    } else if (ended) { const p = pending; pending = null; p.rej(new Error('eof')); }
  };
  const onData = (d) => { buf = Buffer.concat([buf, d]); tick(); };
  const onEnd = () => { ended = true; tick(); };
  sock.on('data', onData); sock.on('end', onEnd); sock.on('close', onEnd); sock.on('error', onEnd);
  return {
    read: (n) => new Promise((res, rej) => { pending = { n, res, rej }; tick(); }),
    /** بایت‌های اضافه را برمی‌گرداند و خواندن را متوقف می‌کند (pipe بعدی دوباره روشن می‌کند) */
    rest() {
      sock.pause();
      sock.removeListener('data', onData); sock.removeListener('end', onEnd); sock.removeListener('close', onEnd); sock.removeListener('error', onEnd);
      const r = buf; buf = Buffer.alloc(0); return r;
    }
  };
}

function ipv6Bytes(ip) {
  let [head, tail] = ip.split('::');
  const h = head ? head.split(':') : [];
  const t = tail !== undefined && tail ? tail.split(':') : [];
  const fill = tail === undefined ? 0 : 8 - h.length - t.length;
  const all = [...h, ...Array(Math.max(fill, 0)).fill('0'), ...t];
  const b = Buffer.alloc(16);
  all.slice(0, 8).forEach((g, i) => b.writeUInt16BE(parseInt(g || '0', 16), i * 2));
  return b;
}

function addrBytes(host) {
  if (net.isIPv4(host)) return Buffer.concat([Buffer.from([1]), Buffer.from(host.split('.').map(Number))]);
  if (net.isIPv6(host)) return Buffer.concat([Buffer.from([4]), ipv6Bytes(host.split('%')[0])]);
  const h = Buffer.from(host, 'utf8');
  return Buffer.concat([Buffer.from([3, h.length]), h]);
}

async function socks5Handshake(sock, rd, up) {
  const hasAuth = up.user != null && up.user !== '';
  sock.write(Buffer.from(hasAuth ? [5, 2, 0, 2] : [5, 1, 0]));
  const m = await rd.read(2);
  if (m[0] !== 5) throw new Error('bad socks version');
  if (m[1] === 2) {
    const u = Buffer.from(up.user || '', 'utf8'), p = Buffer.from(up.pass || '', 'utf8');
    sock.write(Buffer.concat([Buffer.from([1, u.length]), u, Buffer.from([p.length]), p]));
    const r = await rd.read(2);
    if (r[1] !== 0) { const e = new Error('auth'); e.code = 'AUTH'; throw e; }
  } else if (m[1] !== 0) throw new Error('no acceptable method');
}

async function readReply(rd) {
  const h = await rd.read(4);
  if (h[0] !== 5) throw new Error('bad reply');
  let addr;
  if (h[3] === 1) { const a = await rd.read(4); addr = [...a].join('.'); }
  else if (h[3] === 3) { const l = (await rd.read(1))[0]; addr = (await rd.read(l)).toString(); }
  else { const a = await rd.read(16); addr = a.toString('hex'); }
  const p = await rd.read(2);
  return { code: h[1], addr, port: p.readUInt16BE(0) };
}

/** اتصال به یک پراکسی بالادستی و گشودن تونل به host:port. برمی‌گرداند: { sock, leftover } */
async function dialVia(up, host, port, timeout = 10000) {
  const sock = await connectTcp(up.host, up.port, Math.min(timeout, 8000));
  const rd = makeReader(sock);
  try {
    sock.setTimeout(timeout, () => sock.destroy());
    if (up.type === 'http') {
      const auth = up.user ? `Proxy-Authorization: Basic ${Buffer.from(up.user + ':' + (up.pass || '')).toString('base64')}\r\n` : '';
      sock.write(`CONNECT ${host}:${port} HTTP/1.1\r\nHost: ${host}:${port}\r\n${auth}\r\n`);
      let head = '';
      while (!head.endsWith('\r\n\r\n')) head += (await rd.read(1)).toString('latin1');
      if (!/^HTTP\/1\.[01] 2\d\d/.test(head)) throw new Error('upstream refused');
    } else {
      await socks5Handshake(sock, rd, up);
      sock.write(Buffer.concat([Buffer.from([5, 1, 0]), addrBytes(host), Buffer.from([port >> 8, port & 255])]));
      const r = await readReply(rd);
      if (r.code !== 0) { const e = new Error('upstream socks error ' + r.code); e.socksCode = r.code; throw e; }
    }
    sock.setTimeout(0);
    return { sock, leftover: rd.rest() };
  } catch (e) { sock.destroy(); throw e; }
}

/** UDP ASSOCIATE روی یک SOCKS5 بالادستی. */
async function udpAssociateVia(up) {
  const sock = await connectTcp(up.host, up.port, 6000);
  const rd = makeReader(sock);
  try {
    sock.setTimeout(8000, () => sock.destroy());
    await socks5Handshake(sock, rd, up);
    sock.write(Buffer.from([5, 3, 0, 1, 0, 0, 0, 0, 0, 0]));
    const r = await readReply(rd);
    if (r.code !== 0) throw new Error('udp refused');
    sock.setTimeout(0);
    rd.rest();
    sock.on('data', () => {}); sock.resume();      // فقط برای تشخیص بسته شدن اتصال کنترلی
    const relayHost = (!r.addr || r.addr === '0.0.0.0') ? up.host : r.addr;
    return { control: sock, relayHost, relayPort: r.port };
  } catch (e) { sock.destroy(); throw e; }
}

module.exports = { connectTcp, makeReader, dialVia, udpAssociateVia, stripV6 };
