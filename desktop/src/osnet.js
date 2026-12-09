'use strict';
// معادل Net.kt برای ویندوز / مک / لینوکس: آدرس‌های محلی، نام وای‌فای، دروازه‌ها، VPN، باز کردن تنظیمات سیستم.
const os = require('os');
const fs = require('fs');
const path = require('path');
const cp = require('child_process');

const plat = process.platform;

function run(cmd, args = [], timeout = 5000) {
  return new Promise((resolve) => {
    try {
      cp.execFile(cmd, args, { timeout, windowsHide: true, maxBuffer: 4 * 1024 * 1024, encoding: 'utf8' }, (err, stdout, stderr) => {
        resolve({ ok: !err, out: String(stdout || ''), err: String(stderr || '') + (err && err.message ? err.message : '') });
      });
    } catch (e) { resolve({ ok: false, out: '', err: String(e) }); }
  });
}

function detach(cmd, args = []) {
  try { const c = cp.spawn(cmd, args, { detached: true, stdio: 'ignore', windowsHide: true }); c.on('error', () => {}); c.unref(); return true; } catch { return false; }
}

/* ───────── نام دستگاه ───────── */
const deviceName = () => (os.hostname() || 'Computer').replace(/\.(local|lan|home)$/i, '');

/* ───────── طبقه‌بندی کارت‌های شبکه ───────── */
const RE_VPN = /^(tun|tap|wg|utun|ppp|ipsec|wintun|nordlynx|proton|tailscale|ts\d|zt|vpn|cscotun|gpd|ham)/i;
const RE_VIRTUAL = /(docker|veth|br-|virbr|vmnet|vboxnet|vethernet|vmware|virtualbox|hyper-v|wsl|loopback|awdl|llw|anpi|bridge0|gif|stf|ap1$)/i;
const RE_WIFI = /(wi-?fi|wlan|wlp|wireless|airport)/i;
// کارت شبکه‌ی USB: tethering گوشی (rndis/ncm/usb0)، آداپتور USB-اترنت لینوکس (enx…، enp…u…). گوشی‌های اندروید معمولاً 192.168.42.x می‌دهند.
const RE_USB = /^(usb\d*|rndis\d*|ncm\d*|enx[0-9a-f]{12}|enp\d+s\d+u\d+.*|eno\d+u\d+.*)$|(remote ndis|usb)/i;

function classify(name, address) {
  if (RE_VPN.test(name)) return 'vpn';
  if (address && address.startsWith('169.254.')) return 'direct';          // کابل مستقیم / بدون DHCP
  if (/^(192\.168\.137\.1|10\.42\.0\.1|192\.168\.2\.1|192\.168\.12\.1|172\.20\.10\.1|192\.168\.43\.1)$/.test(address)) return 'hotspot';
  if (/^(ap\d|swlan|softap|bridge100|bridge101)/i.test(name) || /local area connection\*/i.test(name)) return 'hotspot';
  if (RE_VIRTUAL.test(name)) return 'virtual';
  if (RE_USB.test(name) || /^192\.168\.42\./.test(address || '')) return 'usb';
  if (RE_WIFI.test(name)) return 'wifi';
  if (plat === 'darwin' && /^en0$/.test(name)) return 'wifi';
  if (/(eth|ethernet|enp|eno|ens|lan)/i.test(name)) return 'ethernet';
  return 'other';
}

function localAddresses(ifaces = os.networkInterfaces()) {
  const out = [];
  for (const [name, list] of Object.entries(ifaces)) {
    for (const a of list || []) {
      if (a.family !== 'IPv4' && a.family !== 4) continue;
      if (a.internal) continue;
      out.push({ name, address: a.address, netmask: a.netmask, mac: a.mac, kind: classify(name, a.address) });
    }
  }
  return out;
}

const RANK = { hotspot: 0, usb: 1, wifi: 1, ethernet: 2, other: 3, direct: 4 };

/** بهترین آدرس برای اشتراک. pref = 'auto' یا نام کارت شبکه. */
function pickAddress(pref = 'auto', list = localAddresses()) {
  if (pref && pref !== 'auto') { const m = list.find((a) => a.name === pref); if (m) return m; }
  const usable = list.filter((a) => a.kind !== 'vpn' && a.kind !== 'virtual');
  usable.sort((a, b) => RANK[a.kind] - RANK[b.kind]);
  return usable[0] || null;
}

const hotspotIp = (list = localAddresses()) => (list.find((a) => a.kind === 'hotspot') || {}).address || null;

/* ───────── VPN ───────── */
let winVpnCache = { t: 0, v: false };
async function refreshWinVpn() {
  if (plat !== 'win32' || Date.now() - winVpnCache.t < 6000) return winVpnCache.v;
  winVpnCache.t = Date.now();
  const r = await run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command',
    "Get-NetAdapter | Where-Object Status -eq 'Up' | ForEach-Object { $_.InterfaceDescription + '|' + $_.Name }"], 6000);
  winVpnCache.v = r.ok && /(TAP-Windows|Wintun|WireGuard|OpenVPN|NordLynx|ProtonVPN|AnyConnect|FortiClient|GlobalProtect|SoftEther|VPN)/i.test(r.out.replace(/Hyper-V|vEthernet/gi, ''));
  return winVpnCache.v;
}

/** آیا یک VPN (کارت شبکه‌ی تونل) روی این کامپیوتر روشن است؟ */
async function isVpnActive() {
  const byName = Object.entries(os.networkInterfaces()).some(([n, l]) => RE_VPN.test(n) && (l || []).some((a) => !a.internal));
  return byName || (await refreshWinVpn());
}

/* ───────── وای‌فای ───────── */
async function currentSsid() {
  if (plat === 'win32') {
    const r = await run('netsh', ['wlan', 'show', 'interfaces']);
    const m = /^\s*SSID\s*:\s*(.+?)\s*$/m.exec(r.out);
    return m ? m[1] : null;
  }
  if (plat === 'darwin') {
    const dev = await macWifiDevice();
    if (!dev) return null;
    const r = await run('networksetup', ['-getairportnetwork', dev]);
    const m = /Current Wi-Fi Network:\s*(.+)/.exec(r.out);
    return m ? m[1].trim() : null;
  }
  const r = await run('nmcli', ['-t', '-f', 'active,ssid', 'dev', 'wifi']);
  for (const line of r.out.split('\n')) if (line.startsWith('yes:')) return line.slice(4).replace(/\\:/g, ':') || null;
  const w = await run('iwgetid', ['-r']);
  return w.ok && w.out.trim() ? w.out.trim() : null;
}

async function macWifiDevice() {
  const r = await run('networksetup', ['-listallhardwareports']);
  const m = /Hardware Port: (?:Wi-Fi|AirPort)\s*\nDevice: (\w+)/.exec(r.out);
  return m ? m[1] : null;
}

const xml = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&apos;');

/** وصل شدن خودکار به وای‌فای (وقتی نام و رمز معلوم است). true = به نظر موفق */
async function wifiConnect(ssid, psk) {
  if (plat === 'win32') {
    const f = path.join(os.tmpdir(), `hs-wifi-${Date.now()}.xml`);
    const sec = psk
      ? `<authEncryption><authentication>WPA2PSK</authentication><encryption>AES</encryption><useOneX>false</useOneX></authEncryption><sharedKey><keyType>passphrase</keyType><protected>false</protected><keyMaterial>${xml(psk)}</keyMaterial></sharedKey>`
      : '<authEncryption><authentication>open</authentication><encryption>none</encryption><useOneX>false</useOneX></authEncryption>';
    fs.writeFileSync(f, `<?xml version="1.0"?><WLANProfile xmlns="http://www.microsoft.com/networking/WLAN/profile/v1"><name>${xml(ssid)}</name><SSIDConfig><SSID><name>${xml(ssid)}</name></SSID></SSIDConfig><connectionType>ESS</connectionType><connectionMode>auto</connectionMode><MSM><security>${sec}</security></MSM></WLANProfile>`);
    try {
      await run('netsh', ['wlan', 'add', 'profile', `filename=${f}`, 'user=current']);
      const r = await run('netsh', ['wlan', 'connect', `name=${ssid}`, `ssid=${ssid}`], 10000);
      return r.ok;
    } finally { try { fs.unlinkSync(f); } catch {} }
  }
  if (plat === 'darwin') {
    const dev = await macWifiDevice(); if (!dev) return false;
    const r = await run('networksetup', ['-setairportnetwork', dev, ssid, ...(psk ? [psk] : [])], 20000);
    return r.ok && !/error|failed/i.test(r.out);
  }
  const r = await run('nmcli', ['dev', 'wifi', 'connect', ssid, ...(psk ? ['password', psk] : [])], 30000);
  return r.ok;
}

/** هات‌اسپات خودکار — فقط لینوکس (NetworkManager). */
const canCreateHotspot = () => plat === 'linux';
async function createHotspot(ssid, psk) {
  if (plat !== 'linux') return { ok: false };
  const r = await run('nmcli', ['dev', 'wifi', 'hotspot', 'ssid', ssid, 'password', psk], 20000);
  return { ok: r.ok };
}
async function stopHotspot() {
  if (plat !== 'linux') return;
  await run('nmcli', ['connection', 'down', 'Hotspot'], 8000);
}

/* ───────── دروازه‌ها (آی‌پی گوشی میزبان وقتی به هات‌اسپاتش وصلیم) ───────── */
async function gateways() {
  const res = new Set();
  if (plat === 'win32') {
    const r = await run('route', ['print', '-4']);
    for (const l of r.out.split('\n')) { const m = /^\s*0\.0\.0\.0\s+0\.0\.0\.0\s+(\d+\.\d+\.\d+\.\d+)/.exec(l); if (m) res.add(m[1]); }
  } else if (plat === 'darwin') {
    const r = await run('netstat', ['-rn', '-f', 'inet']);
    for (const l of r.out.split('\n')) { const m = /^default\s+(\d+\.\d+\.\d+\.\d+)/.exec(l); if (m) res.add(m[1]); }
  } else {
    const r = await run('ip', ['-4', 'route', 'show']);
    for (const l of r.out.split('\n')) { const m = /^default via (\d+\.\d+\.\d+\.\d+)/.exec(l); if (m) res.add(m[1]); }
  }
  // حدس «.1» هر زیرشبکه (برای وقتی که مسیر پیش‌فرض چیز دیگری است)
  for (const a of localAddresses()) {
    if (a.kind === 'vpn' || a.kind === 'virtual') continue;
    const p = a.address.split('.'); p[3] = '1'; const g = p.join('.');
    if (g !== a.address) res.add(g);
  }
  return [...res];
}

/* ───────── باز کردن تنظیمات سیستم ───────── */
function openWifiSettings() {
  if (plat === 'win32') return detach('cmd', ['/c', 'start', '', 'ms-settings:network-wifi']);
  if (plat === 'darwin') return detach('open', ['x-apple.systempreferences:com.apple.wifi-settings-extension']) || detach('open', ['/System/Library/PreferencePanes/Network.prefPane']);
  return detach('gnome-control-center', ['wifi']) || detach('nm-connection-editor') || detach('systemsettings', ['kcm_networkmanagement']);
}
function openHotspotSettings() {
  if (plat === 'win32') return detach('cmd', ['/c', 'start', '', 'ms-settings:network-mobilehotspot']);
  if (plat === 'darwin') return detach('open', ['x-apple.systempreferences:com.apple.Sharing-Settings.extension']);
  return detach('gnome-control-center', ['wifi']) || detach('nm-connection-editor');
}
function openVpnSettings() {
  if (plat === 'win32') return detach('cmd', ['/c', 'start', '', 'ms-settings:network-vpn']);
  if (plat === 'darwin') return detach('open', ['x-apple.systempreferences:com.apple.NetworkExtensionSettingsUI.NESettingsUIExtension']) || detach('open', ['x-apple.systempreferences:com.apple.preference.network']);
  return detach('gnome-control-center', ['network']) || detach('nm-connection-editor');
}

/* ───────── فایروال ویندوز (پورت ورودی برای میزبان) ───────── */
async function firewallAllow(port, udpPort = 47474) {
  if (plat === 'win32') {
    const r = await run('netsh', ['advfirewall', 'firewall', 'add', 'rule', 'name=HotShare', 'dir=in', 'action=allow', 'protocol=TCP', `localport=${port}`, 'profile=any']);
    // پورت UDP کشف خودکار (پیدا شدن کامپیوتر دیگر فقط با کد)
    await run('netsh', ['advfirewall', 'firewall', 'add', 'rule', 'name=HotShare-discovery', 'dir=in', 'action=allow', 'protocol=UDP', `localport=${udpPort}`, 'profile=any']);
    return { ok: r.ok, needsAdmin: !r.ok };
  }
  return { ok: false, unsupported: true };
}

module.exports = {
  run, deviceName, classify, localAddresses, pickAddress, hotspotIp, isVpnActive, currentSsid, wifiConnect,
  canCreateHotspot, createHotspot, stopHotspot, gateways, openWifiSettings, openHotspotSettings, openVpnSettings, firewallAllow, platform: plat
};
