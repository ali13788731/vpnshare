// يک‌بار اجرا شده؛ آیکون‌های Material را به یک فایل کوچک بدون وابستگی تبدیل می‌کند.
const React = require('/opt/npm-tools/node_modules/react');
const { renderToStaticMarkup } = require('/opt/npm-tools/node_modules/react-dom/server');
const md = require('/opt/npm-tools/node_modules/react-icons/md');
const want = {
  home:'MdHome', grid:'MdGridView', info:'MdInfo', shield:'MdShield', share:'MdShare', download:'MdFileDownload',
  settings:'MdSettings', tether:'MdWifiTethering', palette:'MdPalette', tune:'MdTune', security:'MdSecurity',
  language:'MdLanguage', play:'MdPlayArrow', doneall:'MdDoneAll', router:'MdRouter', key:'MdVpnKey', refresh:'MdRefresh',
  check:'MdCheck', checkcircle:'MdCheckCircle', error:'MdErrorOutline', people:'MdPeople', up:'MdArrowUpward',
  down:'MdArrowDownward', copy:'MdContentCopy', qr:'MdQrCode2', scan:'MdQrCodeScanner', keyboard:'MdKeyboard',
  wifi:'MdWifi', power:'MdPowerSettingsNew', timer:'MdTimer', eye:'MdVisibility', eyeoff:'MdVisibilityOff', back:'MdArrowBack',
  chevron:'MdChevronRight', bulb:'MdLightbulb', playcircle:'MdPlayCircle', backspace:'MdBackspace', close:'MdClose',
  computer:'MdComputer', phone:'MdSmartphone', camera:'MdPhotoCamera', battery:'MdBatteryChargingFull',
  monitor:'MdDesktopWindows', lan:'MdLan', link:'MdLink', paste:'MdContentPaste', globe:'MdPublic', dns:'MdDns',
  block:'MdBlock', edit:'MdEdit', help:'MdHelp', tray:'MdMinimize', rocket:'MdRocketLaunch', swap:'MdSwapHoriz',
  firewall:'MdLocalFireDepartment', upload:'MdFileUpload', folder:'MdFolderOpen', image:'MdImage'
};
const out = {}; const miss = [];
for (const [k, n] of Object.entries(want)) {
  const C = md[n]; if (!C) { miss.push(n); continue; }
  const s = renderToStaticMarkup(React.createElement(C));
  out[k] = s.replace(/^<svg[^>]*>/, '').replace(/<\/svg>$/, '');
}
require('fs').writeFileSync(__dirname + '/../renderer/icons.js',
  '/* Material icons (Apache-2.0), viewBox 0 0 24 24 */\nwindow.HS_ICONS = ' + JSON.stringify(out) + ';\n');
console.log('ok', Object.keys(out).length, 'missing:', miss.join(','));
