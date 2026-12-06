'use strict';
const test = require('node:test');
const assert = require('node:assert');
const net = require('net');
const http = require('http');
const dgram = require('dgram');
const P = require('../src/pairing');
const { Socks5Server } = require('../src/socks5-server');
const { probe } = require('../src/socks5-probe');
const { Bridge } = require('../src/bridge');
const { dialVia, udpAssociateVia } = require('../src/dial');

const listen = (srv, port = 0) => new Promise((r) => srv.listen(port, '127.0.0.1', () => r(srv.address().port)));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function echoServer() {
  const s = net.createServer((c) => c.on('data', (d) => c.write(Buffer.concat([Buffer.from('echo:'), d]))));
  return { s, port: await listen(s) };
}
const readSome = (sock, n) => new Promise((res) => { sock.resume(); let b = Buffer.alloc(0); const f = (d) => { b = Buffer.concat([b, d]); if (b.length >= n) { sock.off('data', f); res(b); } }; sock.on('data', f); });

test('pairing: code, port, uri round trip, name encoding (compatible with Android)', () => {
  const code = P.newCode();
  assert.match(code, /^\d{8}$/);
  assert.strictEqual(P.portFor('12345678'), 20000 + 1234 % 20000);
  assert.strictEqual(P.portFor('99999999'), 20000 + 9999 % 20000);
  const uri = P.toUri({ ip: '192.168.1.5', code: '12345678', ssid: 'My Wi-Fi ✓', psk: 'p@ss word', name: 'لپ‌تاپ من' });
  assert.ok(uri.startsWith('hotshare://connect?ip=192.168.1.5&code=12345678'));
  const o = P.parse(uri);
  assert.deepStrictEqual(o, { ip: '192.168.1.5', code: '12345678', ssid: 'My Wi-Fi ✓', psk: 'p@ss word', name: 'لپ‌تاپ من' });
  assert.strictEqual(P.parse('hotshare://connect?code=1234'), null);
  assert.strictEqual(P.parse('https://x'), null);
  assert.strictEqual(P.parse(P.normalizeDigits('hotshare://connect?code=۱۲۳۴۵۶۷۸')).code, '12345678');
  // نام داخل username (همان base64 url-safe بدون padding اندروید)
  const u = P.userFor('Galaxy S23 ✓');
  assert.ok(u.startsWith('hs:') && !/[=+/]/.test(u));
  assert.strictEqual(P.nameFromUser(u), 'Galaxy S23 ✓');
  assert.strictEqual(P.userFor('x'.repeat(40)).length > 3, true);
  assert.strictEqual(P.nameFromUser('plain'), null);
  // معادل Kotlin: Base64.URL_SAFE|NO_WRAP|NO_PADDING از «Pixel»
  assert.strictEqual(P.userFor('Pixel'), 'hs:' + Buffer.from('Pixel').toString('base64').replace(/=+$/, ''));
});

test('host: auth, probe, TCP CONNECT by domain & ip, counters, device list', async () => {
  const echo = await echoServer();
  const code = '40000000', port = P.portFor(code);
  const srv = new Socks5Server({ password: code, port });
  await srv.start();
  try {
    assert.strictEqual(await probe('127.0.0.1', port, code, P.userFor('Phone A')), 'OK');
    assert.strictEqual(await probe('127.0.0.1', port, '11111111', P.userFor('Phone A')), 'WRONG_CODE');

    const user = P.userFor('Pixel 8');
    const { sock } = await dialVia({ type: 'socks5', host: '127.0.0.1', port, user, pass: code }, 'localhost', echo.port);
    sock.write('hello');
    assert.strictEqual((await readSome(sock, 10)).toString(), 'echo:hello');
    const { sock: s2 } = await dialVia({ type: 'socks5', host: '127.0.0.1', port, user, pass: code }, '127.0.0.1', echo.port);
    s2.write('ip'); assert.strictEqual((await readSome(s2, 7)).toString(), 'echo:ip');
    const cl = srv.clients();
    assert.strictEqual(cl.length, 1);
    assert.strictEqual(cl[0].name, 'Pixel 8');
    assert.ok(srv.up >= 7 && srv.down >= 17, `up=${srv.up} down=${srv.down}`);
    sock.destroy(); s2.destroy();

    // مقصد در دسترس نیست ⇒ کد 4
    await assert.rejects(dialVia({ type: 'socks5', host: '127.0.0.1', port, user, pass: code }, '127.0.0.1', 1), (e) => e.socksCode === 4);
  } finally { srv.stop(); echo.s.close(); }
});

test('host: 5 wrong passwords lock the ip for a minute', async () => {
  const code = '40010000', port = P.portFor(code);
  const srv = new Socks5Server({ password: code, port });
  await srv.start();
  try {
    for (let i = 0; i < 5; i++) assert.strictEqual(await probe('127.0.0.1', port, '00000000', 'x'), 'WRONG_CODE');
    assert.strictEqual(await probe('127.0.0.1', port, code, 'x'), 'UNREACHABLE');   // بلاک شد
  } finally { srv.stop(); }
});

test('host: UDP ASSOCIATE relays datagrams', async () => {
  const udp = dgram.createSocket('udp4');
  udp.on('message', (m, r) => udp.send(Buffer.concat([Buffer.from('u:'), m]), r.port, r.address));
  await new Promise((r) => udp.bind(0, '127.0.0.1', r));
  const code = '40020000', port = P.portFor(code);
  const srv = new Socks5Server({ password: code, port });
  await srv.start();
  try {
    const ua = await udpAssociateVia({ type: 'socks5', host: '127.0.0.1', port, user: 'hs:x', pass: code });
    const cli = dgram.createSocket('udp4');
    await new Promise((r) => cli.bind(0, '127.0.0.1', r));
    const pkt = Buffer.concat([Buffer.from([0, 0, 0, 1, 127, 0, 0, 1, udp.address().port >> 8, udp.address().port & 255]), Buffer.from('ping')]);
    const got = new Promise((r) => cli.once('message', (m) => r(m)));
    cli.send(pkt, ua.relayPort, ua.relayHost);
    const m = await got;
    assert.strictEqual(m.subarray(10).toString(), 'u:ping');
    cli.close(); ua.control.destroy();
  } finally { srv.stop(); udp.close(); }
});

test('bridge (receiver side): SOCKS5 + HTTP CONNECT + plain HTTP + UDP through the host', async () => {
  const echo = await echoServer();
  const web = http.createServer((q, r) => r.end('path=' + q.url + ' host=' + q.headers.host));
  const webPort = await listen(web);
  const udp = dgram.createSocket('udp4');
  udp.on('message', (m, r) => udp.send(Buffer.concat([Buffer.from('u:'), m]), r.port, r.address));
  await new Promise((r) => udp.bind(0, '127.0.0.1', r));

  const code = '40030000', port = P.portFor(code);
  const host = new Socks5Server({ password: code, port });
  await host.start();
  const bridge = new Bridge({ upstream: { type: 'socks5', host: '127.0.0.1', port, user: P.userFor('Laptop'), pass: code }, port: 0 });
  const bp = await bridge.start();
  try {
    // 1) SOCKS5 بدون رمز
    const { sock } = await dialVia({ type: 'socks5', host: '127.0.0.1', port: bp }, 'localhost', echo.port);
    sock.write('abc'); assert.strictEqual((await readSome(sock, 8)).toString(), 'echo:abc'); sock.destroy();
    // 2) HTTP CONNECT
    const { sock: s3 } = await dialVia({ type: 'http', host: '127.0.0.1', port: bp }, '127.0.0.1', echo.port);
    s3.write('xyz'); assert.strictEqual((await readSome(s3, 8)).toString(), 'echo:xyz'); s3.destroy();
    // 3) HTTP ساده
    const body = await new Promise((res, rej) => {
      const rq = http.request({ host: '127.0.0.1', port: bp, path: `http://127.0.0.1:${webPort}/hi?x=1`, headers: { Host: `127.0.0.1:${webPort}` } }, (r) => { let b = ''; r.on('data', (d) => b += d); r.on('end', () => res(b)); });
      rq.on('error', rej); rq.end();
    });
    assert.strictEqual(body, `path=/hi?x=1 host=127.0.0.1:${webPort}`);
    // 4) UDP
    const ua = await udpAssociateVia({ type: 'socks5', host: '127.0.0.1', port: bp });
    const cli = dgram.createSocket('udp4'); await new Promise((r) => cli.bind(0, '127.0.0.1', r));
    const got = new Promise((r) => cli.once('message', (m) => r(m)));
    cli.send(Buffer.concat([Buffer.from([0, 0, 0, 1, 127, 0, 0, 1, udp.address().port >> 8, udp.address().port & 255]), Buffer.from('dns')]), ua.relayPort, ua.relayHost);
    assert.strictEqual((await got).subarray(10).toString(), 'u:dns');
    cli.close(); ua.control.destroy();
    assert.ok(bridge.up > 0 && bridge.down > 0);
    assert.strictEqual(host.clients()[0].name, 'Laptop');
  } finally { bridge.stop(); host.stop(); echo.s.close(); web.close(); udp.close(); }
});

test('host: new-device approval (deny blocks, allow forwards) and upstream proxy chaining', async () => {
  const echo = await echoServer();
  // «پراکسی بالادستی» = یک سرور SOCKS5 دیگر (مثل v2ray/Clash روی کامپیوتر)
  const upCode = '40040000', upPort = P.portFor(upCode);
  const upstreamSrv = new Socks5Server({ password: upCode, port: upPort });
  await upstreamSrv.start();

  const code = '40050000', port = P.portFor(code);
  let asked = 0, allow = false;
  const host = new Socks5Server({
    password: code, port, upstream: { type: 'socks5', host: '127.0.0.1', port: upPort, user: 'hs:up', pass: upCode },
    gate: async () => { asked++; await sleep(50); return allow; }
  });
  await host.start();
  try {
    const mk = () => dialVia({ type: 'socks5', host: '127.0.0.1', port, user: P.userFor('Guest'), pass: code }, '127.0.0.1', echo.port);
    await assert.rejects(mk(), (e) => e.socksCode === 2);          // رد شد
    await assert.rejects(mk(), (e) => e.socksCode === 2);
    assert.strictEqual(asked, 1);                                  // فقط یک‌بار پرسیده شد
    host.stop();

    allow = true; asked = 0;
    const host2 = new Socks5Server({ password: code, port, upstream: { type: 'socks5', host: '127.0.0.1', port: upPort, user: 'hs:up', pass: upCode }, gate: async () => { asked++; return true; } });
    await host2.start();
    const { sock } = await mk();
    sock.write('via'); assert.strictEqual((await readSome(sock, 8)).toString(), 'echo:via');
    assert.strictEqual(upstreamSrv.clients().length, 1);           // ترافیک واقعاً از پراکسی بالادستی گذشت
    assert.ok(upstreamSrv.up > 0);
    sock.destroy(); host2.stop();
  } finally { upstreamSrv.stop(); echo.s.close(); }
});
