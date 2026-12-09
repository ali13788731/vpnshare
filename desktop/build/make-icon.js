// آیکون برنامه: مربع گرد با گرادیان برند و نماد اشتراک (از همان آیکون Material رابط).
const sharp = require('/opt/npm-tools/node_modules/sharp');
const fs = require('fs');
const icons = new Function('window', fs.readFileSync(__dirname + '/../renderer/icons.js', 'utf8') + ';return window.HS_ICONS;')({});
const inner = icons.tether.replace('fill="none" d="M0 0h24v24H0z"', 'fill="none" d="M0 0z"');
const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">
<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#22D3EE"/><stop offset=".55" stop-color="#8B5CF6"/><stop offset="1" stop-color="#EC4899"/></linearGradient></defs>
<rect x="64" y="64" width="896" height="896" rx="220" fill="url(#g)"/>
<g transform="translate(212 212) scale(25.2)" fill="#fff">${inner}</g></svg>`;
sharp(Buffer.from(svg)).png().toFile(__dirname + '/icon.png').then(() => console.log('icon ok'));
