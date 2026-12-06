'use strict';
// تست سریع اتصال و رمز (معادل Socks5Probe.kt)
const net = require('net');
const { makeReader } = require('./dial');

/** @returns {Promise<'OK'|'WRONG_CODE'|'UNREACHABLE'>} */
function probe(ip, port, code, user = 'hotshare', timeoutMs = 4000) {
  return new Promise((resolve) => {
    const s = net.connect({ host: ip, port });
    let done = false;
    const fin = (r) => { if (done) return; done = true; clearTimeout(t); s.destroy(); resolve(r); };
    const t = setTimeout(() => fin('UNREACHABLE'), timeoutMs);
    s.on('error', () => fin('UNREACHABLE'));
    s.once('connect', async () => {
      try {
        const rd = makeReader(s);
        s.write(Buffer.from([5, 1, 2]));
        const m = await rd.read(2);
        if (m[0] !== 5 || m[1] !== 2) return fin('UNREACHABLE');
        const u = Buffer.from(user, 'utf8'), p = Buffer.from(code);
        s.write(Buffer.concat([Buffer.from([1, u.length]), u, Buffer.from([p.length]), p]));
        const r = await rd.read(2);
        fin(r[1] === 0 ? 'OK' : 'WRONG_CODE');
      } catch { fin('UNREACHABLE'); }
    });
  });
}

module.exports = { probe };
