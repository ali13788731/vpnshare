'use strict';
// تنظیمات برنامه (معادل Prefs.kt) در یک فایل JSON ساده.
const fs = require('fs');
const path = require('path');
const { newCode } = require('./pairing');
const crypto = require('crypto');

const DEFAULTS = () => ({
  theme: 'system',          // system | light | dark
  lang: 'fa',               // fa | en
  autoStart: false,         // شروع خودکار اشتراک هنگام باز شدن برنامه
  keepAwake: true,          // جلوگیری از خواب رفتن سیستم هنگام اشتراک/اتصال
  autoHotspot: false,       // ساخت هات‌اسپات خودکار (فقط لینوکس)
  autoApprove: true,        // دستگاه‌های جدید بدون پرسیدن پذیرفته شوند
  apSsid: '', apPsk: '',    // نام و رمز وای‌فای/هات‌اسپات (برای QR)
  shareIface: 'auto',       // کارت شبکه‌ای که آدرس آن در QR می‌آید
  code: '',
  deviceId: '',
  trusted: {},              // نام دستگاه‌های «همیشه مجاز»
  tutorialSeen: false, tutorialAtStart: false,
  upstream: { enabled: false, type: 'socks5', host: '127.0.0.1', port: 10808, user: '', pass: '' },
  setSystemProxy: true,     // هنگام دریافت VPN، پراکسی سیستم تنظیم شود
  localPort: 18080,         // پورت پل محلی
  closeToTray: true,        // بستن پنجره = ادامه در پس‌زمینه
  launchAtLogin: false,
  startHidden: false
});

class Prefs {
  constructor(dir) {
    this.file = path.join(dir, 'prefs.json');
    this.d = DEFAULTS();
    try { Object.assign(this.d, JSON.parse(fs.readFileSync(this.file, 'utf8'))); } catch {}
    this.d.upstream = Object.assign(DEFAULTS().upstream, this.d.upstream || {});
    let dirty = false;
    if (!/^\d{8}$/.test(this.d.code || '')) { this.d.code = newCode(); dirty = true; }
    if (!this.d.deviceId) { this.d.deviceId = crypto.randomBytes(6).toString('hex'); dirty = true; }
    if (dirty) this.save();
  }
  get(k) { return this.d[k]; }
  all() { return JSON.parse(JSON.stringify(this.d)); }
  set(patch) {
    for (const [k, v] of Object.entries(patch)) {
      if (!(k in DEFAULTS()) || k === 'deviceId') continue;
      if (k === 'upstream') this.d.upstream = Object.assign({}, this.d.upstream, v);
      else this.d[k] = v;
    }
    this.save();
  }
  save() {
    try { fs.mkdirSync(path.dirname(this.file), { recursive: true }); fs.writeFileSync(this.file, JSON.stringify(this.d, null, 2)); } catch {}
  }
  newCode() { this.d.code = newCode(); this.save(); return this.d.code; }
  isTrusted(name) { return !!this.d.trusted[name]; }
  trust(name) { this.d.trusted[name] = true; this.save(); }
  clearTrusted() { this.d.trusted = {}; this.save(); }
  showTutorialOnStart() { return !this.d.tutorialSeen || this.d.tutorialAtStart; }
}

module.exports = { Prefs, DEFAULTS };
