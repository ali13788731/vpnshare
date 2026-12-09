'use strict';
const test = require('node:test');
const assert = require('node:assert');
const dgram = require('dgram');
const D = require('../src/discovery');
const osnet = require('../src/osnet');
const { Socks5Server } = require('../src/socks5-server');

const freeUdp = () => new Promise((r) => { const s = dgram.createSocket('udp4'); s.bind(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => r(p)); }); });

test('classify: usb, direct cable, wifi, hotspot', () => {
  assert.strictEqual(osnet.classify('Ethernet 3', '169.254.10.20'), 'direct');
  assert.strictEqual(osnet.classify('Ethernet 3', '192.168.42.55'), 'usb');
  assert.strictEqual(osnet.classify('enx0a1b2c3d4e5f', '10.0.0.5'), 'usb');
  assert.strictEqual(osnet.classify('rndis0', '10.0.0.5'), 'usb');
  assert.strictEqual(osnet.classify('Wi-Fi', '192.168.1.5'), 'wifi');
  assert.strictEqual(osnet.classify('Ethernet', '192.168.1.5'), 'ethernet');
  const pick = osnet.pickAddress('auto', [{ name: 'x', address: '169.254.1.1', kind: 'direct' }, { name: 'Ethernet', address: '192.168.1.5', kind: 'ethernet' }]);
  assert.strictEqual(pick.address, '192.168.1.5');
});

test('broadcastOf and scan candidates', () => {
  assert.strictEqual(D.broadcastOf('192.168.42.7', '255.255.255.0'), '192.168.42.255');
  assert.strictEqual(D.broadcastOf('10.1.2.3', '255.255.0.0'), '10.1.255.255');
  const c = D.scanCandidates([{ address: '192.168.1.5', netmask: '255.255.255.0', kind: 'wifi' }, { address: '169.254.3.3', netmask: '255.255.0.0', kind: 'direct' }]);
  assert.strictEqual(c.length, 253); assert.ok(!c.includes('192.168.1.5')); assert.ok(!c.some((x) => x.startsWith('169.')));
  const small = D.scanCandidates([{ address: '192.168.1.70', netmask: '255.255.255.192', kind: 'ethernet' }]);
  assert.strictEqual(small.length, 61);
});

test('UDP discovery: responder answers only for its own port', async () => {
  const dp = await freeUdp();
  const r = new D.Responder({ getPort: () => 23456, discoveryPort: dp });
  assert.ok(await r.start());
  try {
    const targets = [{ bind: '127.0.0.1', dest: ['127.0.0.1'] }];
    assert.deepStrictEqual(await D.discover({ port: 23456, targets, discoveryPort: dp, skip: [], timeout: 500 }), ['127.0.0.1']);
    assert.deepStrictEqual(await D.discover({ port: 23457, targets, discoveryPort: dp, skip: [], timeout: 400 }), []);
    assert.deepStrictEqual(await D.discover({ port: 23456, targets, discoveryPort: dp, skip: ['127.0.0.1'], timeout: 400 }), []);
  } finally { r.stop(); }
});

test('subnet scan finds a SOCKS5 host by code (phone app has no UDP)', async () => {
  const code = '50300000', port = 25030;
  const srv = new Socks5Server({ password: code, port }); await srv.start();
  try {
    const hit = await D.scan({ locals: [{ address: '127.0.0.9', netmask: '255.255.255.0', kind: 'ethernet' }], port, code, user: 'hs:x', timeout: 400 });
    assert.deepStrictEqual(hit && hit.res, 'OK');
    const miss = await D.scan({ locals: [{ address: '127.0.0.9', netmask: '255.255.255.0', kind: 'ethernet' }], port, code: '50300001', user: 'hs:x', timeout: 400 });
    assert.strictEqual(miss && miss.res, 'WRONG_CODE');
  } finally { srv.stop(); }
});
