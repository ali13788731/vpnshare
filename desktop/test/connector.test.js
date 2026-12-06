'use strict';
const test = require('node:test');
const assert = require('node:assert');
const net = require('net');
const os = require('os');
const fs = require('fs');
const path = require('path');
const P = require('../src/pairing');
const { Prefs } = require('../src/prefs');
const { Socks5Server } = require('../src/socks5-server');
const { HostService } = require('../src/host-service');
const { Connector } = require('../src/connector');
const { dialVia } = require('../src/dial');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const waitFor = async (fn, ms = 6000) => { const t = Date.now(); while (Date.now() - t < ms) { const v = fn(); if (v) return v; await sleep(40); } throw new Error('waitFor timeout'); };
const readSome = (sock, n) => new Promise((res) => { sock.resume(); let b = Buffer.alloc(0); const f = (d) => { b = Buffer.concat([b, d]); if (b.length >= n) { sock.off('data', f); res(b); } }; sock.on('data', f); });
const tmp = () => fs_mk();
const fs_mk = () => fs.mkdtempSync(path.join(os.tmpdir(), 'hs-'));

// سیستم‌عامل جعلی: همه‌چیز روی 127.0.0.1
const fakeOs = (extra = {}) => ({
  deviceName: () => 'TEST-PC', localAddresses: () => [{ name: 'eth0', address: '127.0.0.1', kind: 'ethernet' }],
  pickAddress: () => ({ name: 'eth0', address: '127.0.0.1', kind: 'ethernet' }), isVpnActive: async () => true, currentSsid: async () => null,
  gateways: async () => ['127.0.0.1'], wifiConnect: async () => false, canCreateHotspot: () => false, createHotspot: async () => ({ ok: false }), stopHotspot: async () => {},
  ...extra
});
const fakeProxy = () => { const log = []; return { log, apply: async (h, p) => { log.push(['apply', h, p]); return { ok: true, backup: { plat: 'x' } }; }, restore: async () => { log.push(['restore']); return true; } }; };

test('host service: real state, QR offer, device list', async () => {
  const prefs = new Prefs(tmp()); prefs.set({ code: '50000000', apSsid: 'MyNet', apPsk: 'secret12' });
  const host = new HostService({ prefs, os: fakeOs() });
  assert.ok(await host.start());
  try {
    const s = host.state;
    assert.strictEqual(s.running, true); assert.strictEqual(s.vpn, true); assert.strictEqual(s.ip, '127.0.0.1');
    const o = host.offer();
    assert.deepStrictEqual(o, { ip: '127.0.0.1', code: '50000000', ssid: 'MyNet', psk: 'secret12', name: 'TEST-PC' });
    const uri = P.toUri(o); assert.strictEqual(P.parse(uri).ssid, 'MyNet');
    const { sock } = await dialVia({ type: 'socks5', host: '127.0.0.1', port: P.portFor('50000000'), user: P.userFor('Pixel'), pass: '50000000' }, '127.0.0.1', host.server.port || P.portFor('50000000')).catch(() => ({ sock: null }));
    if (sock) sock.destroy();
    await waitFor(() => host.state.devices.some((d) => d.name === 'Pixel') || host.server.clients().length);
    await sleep(1100);
    assert.ok(host.state.clients >= 1);
  } finally { await host.stop(); }
  assert.strictEqual(host.state.running, false);
});

test('host service: port busy error + manual approval flow', async () => {
  const prefs = new Prefs(tmp()); prefs.set({ code: '50010000', autoApprove: false });
  const blocker = net.createServer(); await new Promise((r) => blocker.listen(P.portFor('50010000'), '0.0.0.0', r));
  const h1 = new HostService({ prefs, os: fakeOs() });
  assert.strictEqual(await h1.start(), false); assert.strictEqual(h1.state.error, 'PORT_BUSY');
  blocker.close(); await sleep(50);

  const host = new HostService({ prefs, os: fakeOs() });
  await host.start();
  host.on('ask', () => setTimeout(() => host.answer('ALWAYS'), 100));
  try {
    const port = P.portFor('50010000');
    const echo = net.createServer((c) => c.on('data', (d) => c.write(d))); await new Promise((r) => echo.listen(0, '127.0.0.1', r));
    const { sock } = await dialVia({ type: 'socks5', host: '127.0.0.1', port, user: P.userFor('Friend'), pass: '50010000' }, '127.0.0.1', echo.address().port);
    sock.write('ok'); assert.strictEqual((await readSome(sock, 2)).toString(), 'ok');
    assert.strictEqual(prefs.isTrusted('Friend'), true);                // «همیشه مجاز» ذخیره شد
    sock.destroy(); echo.close();
  } finally { await host.stop(); }
});

test('connector: connects through the host, sets/restores system proxy, wrong code, host stops', async () => {
  const code = '50020000', port = P.portFor(code);
  const srv = new Socks5Server({ password: code, port }); await srv.start();
  const echo = net.createServer((c) => c.on('data', (d) => c.write(Buffer.concat([Buffer.from('E:'), d])))); await new Promise((r) => echo.listen(0, '127.0.0.1', r));
  const prefs = new Prefs(tmp()); prefs.set({ localPort: 0 });
  const proxy = fakeProxy();
  const c = new Connector({ prefs, os: fakeOs(), sysproxy: proxy });
  const states = []; c.on('flow', (f) => states.push(f.s + (f.stage ? ':' + f.stage : '')));
  try {
    await c.connectOffer({ ip: '127.0.0.1', code, ssid: null, psk: null, name: 'Mr.PC phone' });
    assert.strictEqual(c.flow.s, 'done'); assert.strictEqual(c.flow.host, 'Mr.PC phone'); assert.strictEqual(c.flow.proxySet, true);
    assert.deepStrictEqual(states.slice(0, 3), ['working:WIFI', 'working:VERIFY', 'working:TUNNEL']);
    assert.deepStrictEqual(proxy.log[0].slice(0, 2), ['apply', '127.0.0.1']);
    // ترافیک واقعی از پل محلی عبور می‌کند
    const { sock } = await dialVia({ type: 'socks5', host: '127.0.0.1', port: c.flow.port }, '127.0.0.1', echo.address().port);
    sock.write('hi'); assert.strictEqual((await readSome(sock, 4)).toString(), 'E:hi'); sock.destroy();
    assert.ok(c.stats().up >= 2);
    assert.strictEqual(srv.clients()[0].name, 'TEST-PC');
    await c.disconnect();
    assert.strictEqual(c.flow.s, 'idle'); assert.strictEqual(proxy.log.at(-1)[0], 'restore');

    // کد اشتباه
    await c.connectOffer({ ip: '127.0.0.1', code: '50029999', name: 'x' });   // همان پورت (۴ رقم اول)، رمز اشتباه
    assert.strictEqual(c.flow.s, 'failed'); assert.strictEqual(c.flow.error, 'WRONG_CODE');
    c.reset();

    // میزبان وسط کار قطع می‌شود ⇒ HOST_STOPPED
    await c.connectOffer({ ip: '127.0.0.1', code, name: 'x' });
    assert.strictEqual(c.flow.s, 'done');
    srv.stop();
    await waitFor(() => c.flow.s === 'failed', 15000);
    assert.strictEqual(c.flow.error, 'HOST_STOPPED');
    assert.strictEqual(proxy.log.at(-1)[0], 'restore');
  } finally { await c.cancel(); srv.stop(); echo.close(); }
});

test('connector: unreachable host shows the Wi-Fi guide, can be cancelled; known Wi-Fi is joined automatically', async () => {
  const prefs = new Prefs(tmp());
  let joined = null, onNet = false;
  const o = fakeOs({ wifiConnect: async (s, p) => { joined = [s, p]; return false; }, currentSsid: async () => (onNet ? 'Other' : null), localAddresses: () => (onNet ? [{ name: 'wlan0', address: '127.0.0.1', kind: 'wifi' }] : []) });
  const c = new Connector({ prefs, os: o, sysproxy: fakeProxy() });
  const p = c.connectOffer({ ip: '127.0.0.1', code: '50030000', ssid: 'HostNet', psk: 'pass1234', name: 'H' });
  await waitFor(() => c.flow.s === 'needwifi');
  assert.strictEqual(c.flow.expected, 'HostNet'); assert.strictEqual(c.flow.hasKey, true);
  assert.deepStrictEqual(joined, ['HostNet', 'pass1234']);                   // تلاش خودکار انجام شد
  assert.strictEqual(c.flow.reason, 'JOIN_FAILED');
  onNet = true;                                                              // به وای‌فای دیگری وصل می‌شویم
  await waitFor(() => c.flow.reason === 'WRONG_NETWORK' && c.flow.current === 'Other', 6000);
  await c.cancel(); await p;
  assert.strictEqual(c.flow.s, 'idle');
});
