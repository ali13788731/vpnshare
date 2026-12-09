'use strict';
const { app, BrowserWindow, Tray, Menu, ipcMain, shell, Notification, powerSaveBlocker, nativeImage, session } = require('electron');
const path = require('path');
const fs = require('fs');

const Pairing = require('./src/pairing');
const { Prefs } = require('./src/prefs');
const osnet = require('./src/osnet');
const sysproxy = require('./src/sysproxy');
const { HostService } = require('./src/host-service');
const { Connector } = require('./src/connector');
const S = require('./src/main-strings');

if (!app.requestSingleInstanceLock()) { app.quit(); process.exit(0); }
app.setName('HotShare');
Menu.setApplicationMenu(null);

let win = null, tray = null, quitting = false, blockerId = null;
let prefs, host, conn, detectedProxy = null, detectedT = 0, vpnNow = false;
const backupFile = () => path.join(app.getPath('userData'), 'proxy-backup.json');
const L = () => (prefs ? prefs.get('lang') : 'fa');

/* ───────── پنجره و سینی ───────── */
function createWindow(show = true) {
  win = new BrowserWindow({
    width: 1120, height: 780, minWidth: 900, minHeight: 620, show,
    backgroundColor: '#0B1020', title: 'HotShare', autoHideMenuBar: true,
    icon: path.join(__dirname, 'build', 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true }
  });
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  win.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (e) => e.preventDefault());
  win.on('close', (e) => {
    if (!quitting && tray && prefs.get('closeToTray')) {
      e.preventDefault(); win.hide();
    }
  });
  win.on('closed', () => { win = null; });
}

function showWindow() { if (!win) createWindow(); else { win.show(); win.focus(); } }

function buildTray() {
  try {
    const img = nativeImage.createFromPath(path.join(__dirname, 'build', 'icon.png')).resize({ width: 18, height: 18 });
    tray = new Tray(img); tray.setToolTip('HotShare');
    tray.on('click', showWindow);
    refreshTray();
  } catch { tray = null; }
}
function refreshTray() {
  if (!tray) return;
  const lang = L();
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: S.t(lang, 'trayOpen'), click: showWindow },
    { type: 'separator' },
    { label: S.t(lang, 'trayQuit'), click: () => { quitting = true; app.quit(); } }
  ]));
}

/* ───────── وضعیت برای رابط ───────── */
async function refreshDetected() {
  if (Date.now() - detectedT < 6000) return;
  detectedT = Date.now();
  const p = await sysproxy.read();
  vpnNow = await osnet.isVpnActive();
  detectedProxy = p.enabled && !(conn.bridge && p.server.includes(String(conn.bridge.port))) ? p.server : null;
}

function snapshot() {
  const addrs = osnet.localAddresses();
  const offer = host.offer();
  return {
    prefs: prefs.all(),
    host: host.state,
    flow: conn.flow,
    stats: conn.stats(),
    offer, uri: offer.ip ? Pairing.toUri(offer) : null,
    env: {
      platform: process.platform, deviceName: osnet.deviceName(), canHotspot: osnet.canCreateHotspot(),
      addrs, onNetwork: addrs.some((a) => a.kind !== 'vpn' && a.kind !== 'virtual'),
      detectedProxy, vpn: vpnNow, version: app.getVersion(), hasFirewall: process.platform === 'win32'
    }
  };
}

let lastPush = 0;
function push(force) {
  if (!win || win.isDestroyed() || (!win.isVisible() && !force)) return;
  if (!force && Date.now() - lastPush < 250) return;
  lastPush = Date.now();
  win.webContents.send('state', snapshot());
}
const event = (ev) => { if (win && !win.isDestroyed()) win.webContents.send('event', ev); };

function updateBlocker() {
  const need = prefs.get('keepAwake') && (host.state.running || conn.isBusy());
  if (need && blockerId === null) blockerId = powerSaveBlocker.start('prevent-app-suspension');
  if (!need && blockerId !== null) { powerSaveBlocker.stop(blockerId); blockerId = null; }
}

function notify(title, body) {
  try { if (Notification.isSupported()) new Notification({ title, body, silent: false }).show(); } catch {}
}

/* ───────── اتصال بین ماژول‌ها ───────── */
function wire() {
  host = new HostService({ prefs });
  conn = new Connector({
    prefs,
    saveBackup: (b) => { try { fs.writeFileSync(backupFile(), JSON.stringify(b)); } catch {} },
    clearBackup: () => { try { fs.unlinkSync(backupFile()); } catch {} }
  });
  host.on('state', () => { updateBlocker(); push(); });
  conn.on('flow', () => { updateBlocker(); push(true); });
  host.on('joined', (d) => { event({ type: 'joined', name: d.name }); if (!win || !win.isVisible()) notify('HotShare', S.joined(L(), d.name)); });
  host.on('ask', (r) => { showWindow(); event({ type: 'ask', req: r }); notify(S.t(L(), 'notifAskTitle'), r.name + ' ' + S.t(L(), 'approveBody')); push(true); });
  setInterval(() => { refreshDetected().catch(() => {}); push(); }, 1000);
}

/* ───────── فرمان‌های رابط ───────── */
const cmds = {
  getState: async () => { await refreshDetected(); return snapshot(); },
  hostStart: async () => {
    if (conn.isBusy()) return { error: 'OWN_VPN_BUSY' };
    const ok = await host.start(); push(true);
    return ok ? { ok: true } : { error: host.state.error };
  },
  hostStop: async () => { await host.stop(); push(true); return { ok: true }; },
  hostNewCode: async (_a) => { const was = host.state.running; prefs.newCode(); if (was) await host.start(); push(true); return { ok: true }; },
  connectCode: async ({ code, ip }) => {
    if (host.state.running) return { error: 'SHARING' };
    code = Pairing.normalizeDigits(String(code || '')).replace(/\D/g, '');
    if (!/^\d{8}$/.test(code)) return { error: 'BAD' };
    if (ip && !/^\d{1,3}(\.\d{1,3}){3}$/.test(ip.trim())) return { error: 'BAD' };
    conn.connectCode(code, ip ? ip.trim() : null); return { ok: true };
  },
  connectUri: async (text) => {
    if (host.state.running) return { error: 'SHARING' };
    const t = Pairing.normalizeDigits(String(text || '').trim());
    let o = Pairing.parse(t);
    if (!o && /^\d{8}$/.test(t.replace(/\s/g, ''))) o = { ip: null, code: t.replace(/\s/g, ''), ssid: null, psk: null, name: null };
    if (!o) return { error: 'BAD' };
    conn.connectOffer(o); return { ok: true };
  },
  cancel: async () => { await conn.cancel(); push(true); return { ok: true }; },
  disconnect: async () => { await conn.disconnect(); push(true); return { ok: true }; },
  resetFlow: async () => { conn.reset(); push(true); return { ok: true }; },
  retryJoin: async () => { conn.retryWifiJoin(); return { ok: true }; },
  retryLast: async () => { if (conn.lastOffer) conn.connectOffer(conn.lastOffer); return { ok: true }; },
  setPrefs: async (patch) => {
    prefs.set(patch || {});
    if ('launchAtLogin' in patch) app.setLoginItemSettings({ openAtLogin: !!patch.launchAtLogin, args: patch.launchAtLogin ? ['--hidden'] : [] });
    if ('lang' in patch) refreshTray();
    if (host.state.running && ['upstream', 'autoApprove', 'shareIface'].some((k) => k in patch)) await host.start();
    updateBlocker(); push(true); return { ok: true };
  },
  clearTrusted: async () => { prefs.clearTrusted(); push(true); return { ok: true }; },
  answer: async (choice) => { host.answer(choice); return { ok: true }; },
  openWifi: async () => osnet.openWifiSettings(),
  openHotspot: async () => osnet.openHotspotSettings(),
  openVpn: async () => osnet.openVpnSettings(),
  firewall: async () => osnet.firewallAllow(host.state.port || Pairing.portFor(prefs.get('code'))),
  wifiJoinSaved: async () => ({ ok: false }),
  quit: async () => { quitting = true; app.quit(); },
  openExternal: async (u) => { if (/^https:\/\//.test(u)) shell.openExternal(u); }
};

ipcMain.handle('hs', async (_e, cmd, arg) => {
  try { return cmds[cmd] ? await cmds[cmd](arg) : { error: 'UNKNOWN' }; } catch (e) { return { error: String(e && e.message || e) }; }
});

/* ───────── چرخه‌ی عمر ───────── */
app.on('second-instance', showWindow);
app.on('activate', showWindow);
app.on('window-all-closed', () => {});

let cleaned = false;
app.on('before-quit', async (e) => {
  quitting = true;
  if (cleaned) return;
  e.preventDefault(); cleaned = true;
  try { await host.stop(); await conn.cancel(); } catch {}
  app.quit();
});

app.whenReady().then(async () => {
  prefs = new Prefs(app.getPath('userData'));
  // اگر دفعه‌ی قبل بد بسته شده بود، پراکسی سیستم را برگردان
  try { const b = JSON.parse(fs.readFileSync(backupFile(), 'utf8')); await sysproxy.restore(b); fs.unlinkSync(backupFile()); } catch {}
  wire();
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb) => cb(perm === 'media'));
  session.defaultSession.setPermissionCheckHandler((wc, perm) => perm === 'media');
  const hidden = process.argv.includes('--hidden') || prefs.get('startHidden');
  createWindow(!hidden);
  buildTray();
  if (prefs.get('autoStart')) host.start().then(() => push(true));
});
