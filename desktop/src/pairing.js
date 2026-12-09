'use strict';
// همان قرارداد نسخه‌ی اندروید (Pairing.kt): کد ۸ رقمی = رمز SOCKS5 و پورت از روی کد ساخته می‌شود.
const crypto = require('crypto');

const newCode = () => Array.from({ length: 8 }, () => crypto.randomInt(10)).join('');

const portFor = (code) => {
  const n = parseInt(String(code).slice(0, 4), 10);
  return 20000 + ((Number.isNaN(n) ? 0 : n) % 20000);
};

const pretty = (code) => String(code).replace(/(\d{4})(?=\d)/g, '$1  ');

const enc = (v) => encodeURIComponent(v);

function toUri(o) {
  const q = [];
  if (o.ip) q.push('ip=' + enc(o.ip));
  q.push('code=' + enc(o.code));
  if (o.ssid) q.push('ssid=' + enc(o.ssid));
  if (o.psk) q.push('psk=' + enc(o.psk));
  if (o.name) q.push('n=' + enc(o.name));
  return 'hotshare://connect?' + q.join('&');
}

function normalizeDigits(s) {
  return String(s).replace(/[۰-۹]/g, (c) => String(c.charCodeAt(0) - 0x06f0))
    .replace(/[٠-٩]/g, (c) => String(c.charCodeAt(0) - 0x0660));
}

function parse(text) {
  try {
    const t = normalizeDigits(String(text).trim());
    if (!/^hotshare:\/\//i.test(t)) return null;
    const qi = t.indexOf('?');
    if (qi < 0) return null;
    const p = new URLSearchParams(t.slice(qi + 1));
    const code = p.get('code');
    if (!code || !/^\d{8}$/.test(code)) return null;
    const ip = p.get('ip');
    if (ip && !/^\d{1,3}(\.\d{1,3}){3}$/.test(ip)) return null;
    return { ip: ip || null, code, ssid: p.get('ssid') || null, psk: p.get('psk') || null, name: p.get('n') || null };
  } catch { return null; }
}

// نام دستگاه گیرنده داخل username (hs:<base64url>) تا میزبان بتواند نشان بدهد چه کسی وصل است
const b64 = (buf) => buf.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const unb64 = (s) => Buffer.from(s.replace(/-/g, '+').replace(/_/g, '/'), 'base64');

function userFor(name) {
  const n = String(name || '').trim().slice(0, 24) || 'Device';
  return 'hs:' + b64(Buffer.from(n, 'utf8'));
}

function nameFromUser(u) {
  if (!u || !u.startsWith('hs:')) return null;
  try { return unb64(u.slice(3)).toString('utf8').trim() || null; } catch { return null; }
}

module.exports = { newCode, portFor, pretty, toUri, parse, userFor, nameFromUser, normalizeDigits };
