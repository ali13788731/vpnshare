'use strict';
// رشته‌های لازم در پردازش اصلی (اعلان‌ها و سینی) — از همان فایل رابط خوانده می‌شود.
const fs = require('fs');
const path = require('path');
let data = null;
function load() {
  if (data) return data;
  try { const w = {}; new Function('window', fs.readFileSync(path.join(__dirname, '..', 'renderer', 'strings.js'), 'utf8'))(w); data = w.HS_STRINGS; } catch { data = { fa: {}, en: {} }; }
  return data;
}
const t = (lang, k) => (load()[lang] || {})[k] || (load().en || {})[k] || k;
const joined = (lang, name) => (lang === 'fa' ? `${name} به VPN شما وصل شد` : `${name} connected to your VPN`);
module.exports = { t, joined };
