// سازگاری QR: خروجی را به PNG تبدیل می‌کنیم و با OpenCV (دیکودر مستقل) می‌خوانیم.
const QR = require('../renderer/qr.js');
const P = require('../src/pairing');
const fs = require('fs');
const cases = [
  'hotshare://connect?ip=192.168.1.5&code=12345678',
  P.toUri({ ip: '192.168.137.1', code: '98765432', ssid: 'Home Wi-Fi 5G', psk: 'correct horse battery', name: 'DESKTOP-MRPC' }),
  P.toUri({ ip: '10.42.0.1', code: '00112233', ssid: 'مودم-خانه', psk: 'رمز-خیلی-طولانی-۱۲۳۴۵۶۷۸۹۰', name: 'لپ‌تاپ علی با نام بلند' }),
  'x'.repeat(130), 'y'.repeat(300), 'z'.repeat(600)
];
const out = [];
for (const [i, t] of cases.entries()) {
  for (const lvl of ['L', 'M', 'Q', 'H']) {
    let q; try { q = QR.encode(t, lvl); } catch { continue; }
    const scale = 8, quiet = 4, n = q.size, W = (n + quiet * 2) * scale;
    const rows = []; // PGM (P5) سیاه‌وسفید
    const buf = Buffer.alloc(W * W, 255);
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) if (q.modules[y][x])
      for (let dy = 0; dy < scale; dy++) for (let dx = 0; dx < scale; dx++) buf[((y + quiet) * scale + dy) * W + (x + quiet) * scale + dx] = 0;
    const f = `/tmp/qr_${i}_${lvl}.pgm`;
    fs.writeFileSync(f, Buffer.concat([Buffer.from(`P5 ${W} ${W} 255\n`), buf]));
    out.push({ f, text: t, v: q.version, lvl });
  }
}
fs.writeFileSync('/tmp/qr_cases.json', JSON.stringify(out));
console.log('generated', out.length, 'versions:', [...new Set(out.map((o) => o.v))].sort((a, b) => a - b).join(','));
