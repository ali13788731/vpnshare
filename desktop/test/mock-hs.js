// API ساختگی فقط برای پیش‌نمایش رابط در مرورگر (Playwright). در برنامه‌ی واقعی استفاده نمی‌شود.
(() => {
  window.__HS_FAST = true;
  const subs = [], evs = [];
  const st = {
    prefs: { theme: 'dark', lang: 'fa', autoStart: false, keepAwake: true, autoHotspot: false, autoApprove: true, apSsid: '', apPsk: '', shareIface: 'auto', code: '48210937', deviceId: 'x', trusted: { Pixel: true },
      tutorialSeen: true, tutorialAtStart: false, upstream: { enabled: false, type: 'socks5', host: '127.0.0.1', port: 10808, user: '', pass: '' }, setSystemProxy: true, localPort: 18080, closeToTray: true, launchAtLogin: false, startHidden: false },
    host: { running: false, clients: 0, devices: [], up: 0, down: 0, error: null, ip: null, ssid: null, psk: null, ap: 'NONE', vpn: false, vpnKind: 'none', iface: null, ifaceKind: null, port: 0, network: false, pending: null },
    flow: { s: 'idle' }, stats: { up: 0, down: 0, port: 0 },
    offer: { ip: '192.168.1.23', code: '48210937', ssid: null, psk: null, name: 'MRPC-LAPTOP' }, uri: 'hotshare://connect?ip=192.168.1.23&code=48210937&n=MRPC-LAPTOP',
    env: { platform: 'win32', deviceName: 'MRPC-LAPTOP', canHotspot: false, addrs: [{ name: 'Wi-Fi', address: '192.168.1.23', kind: 'wifi' }, { name: 'Ethernet', address: '10.0.0.8', kind: 'ethernet' }], onNetwork: true, detectedProxy: null, vpn: true, version: '1.0.0', hasFirewall: true }
  };
  const push = () => subs.forEach((f) => f(JSON.parse(JSON.stringify(st))));
  const merge = (a, b) => { for (const k in b) { if (b[k] && typeof b[k] === 'object' && !Array.isArray(b[k]) && a[k] && typeof a[k] === 'object') merge(a[k], b[k]); else a[k] = b[k]; } };
  window.__mock = { set: (p) => { merge(st, p); push(); }, st, push };
  window.hs = {
    onState: (f) => { subs.push(f); return () => {}; }, onEvent: (f) => { evs.push(f); return () => {}; },
    call: async (cmd, arg) => {
      switch (cmd) {
        case 'getState': return JSON.parse(JSON.stringify(st));
        case 'hostStart': Object.assign(st.host, { running: true, ip: '192.168.1.23', iface: 'Wi-Fi', ifaceKind: 'wifi', network: true, vpn: true, vpnKind: 'tunnel', port: 28210 }); push(); return { ok: true };
        case 'hostStop': Object.assign(st.host, { running: false, clients: 0, devices: [] }); push(); return { ok: true };
        case 'setPrefs': merge(st.prefs, arg); push(); return { ok: true };
        case 'connectCode': case 'connectUri': st.flow = { s: 'working', stage: 'WIFI', host: 'Pixel 8' }; push(); return { ok: true };
        case 'cancel': case 'disconnect': case 'resetFlow': st.flow = { s: 'idle' }; push(); return { ok: true };
        default: return { ok: true };
      }
    }
  };
})();
