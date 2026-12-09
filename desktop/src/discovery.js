'use strict';
// پیدا کردن خودکار میزبان فقط با «کد ۸ رقمی» — برای کامپیوتر↔کامپیوتر (LAN، وای‌فای، کابل مستقیم) و USB گوشی.
//  ۱) کشف UDP: گیرنده روی همه‌ی کارت‌های شبکه broadcast می‌فرستد؛ میزبانِ دارای همان پورت جواب می‌دهد.
//     این روش روی «کابل مستقیم» (آدرس‌های 169.254.x.x که تصادفی‌اند) هم کار می‌کند.
//  ۲) اسکن /24: برای میزبان‌هایی که UDP ندارند (برنامه‌ی گوشی). فقط یک پورت و یک دست‌دهی SOCKS5 امتحان می‌شود.
const dgram = require('dgram');
const { probe } = require('./socks5-probe');

const DISCOVERY_PORT = 47474;                 // پورت UDP
const QUERY = 'HSQ1:', ANSWER = 'HSA1:';

const ipToInt = (ip) => ip.split('.').reduce((a, p) => ((a << 8) | (Number(p) & 255)) >>> 0, 0);
const intToIp = (n) => [n >>> 24, (n >>> 16) & 255, (n >>> 8) & 255, n & 255].join('.');

/** آدرس broadcast مستقیم یک زیرشبکه: 192.168.42.7 / 255.255.255.0 ← 192.168.42.255 */
function broadcastOf(ip, mask) {
  if (!mask || !/^\d+\.\d+\.\d+\.\d+$/.test(mask)) return null;
  return intToIp((ipToInt(ip) | (~ipToInt(mask) >>> 0)) >>> 0);
}

/* ───────── سمت میزبان ───────── */
class Responder {
  /** @param {{getPort:()=>number, discoveryPort?:number}} o */
  constructor(o) { this.getPort = o.getPort; this.discoveryPort = o.discoveryPort || DISCOVERY_PORT; this.sock = null; }

  start() {
    return new Promise((resolve) => {
      let s;
      try { s = dgram.createSocket({ type: 'udp4', reuseAddr: true }); } catch { return resolve(false); }
      s.on('error', () => { try { s.close(); } catch {} if (this.sock === s) this.sock = null; resolve(false); });
      s.on('message', (msg, r) => {
        const m = String(msg);
        if (m !== QUERY + this.getPort()) return;            // فقط وقتی پورت پرسیده‌شده همین میزبان است
        try { s.send(Buffer.from(ANSWER + this.getPort()), r.port, r.address); } catch {}
      });
      s.bind(this.discoveryPort, '0.0.0.0', () => { this.sock = s; resolve(true); });
    });
  }

  stop() { if (this.sock) { try { this.sock.close(); } catch {} this.sock = null; } }
}

/* ───────── سمت گیرنده ───────── */
const usable = (a) => a.kind !== 'vpn' && a.kind !== 'virtual';

/** برای هر کارت شبکه، یک سوکت متصل به همان کارت و مقصدهای broadcast آن */
function targetsFor(locals) {
  return locals.filter(usable).map((a) => {
    const dest = new Set(['255.255.255.255']);
    const b = broadcastOf(a.address, a.netmask);
    if (b) dest.add(b);
    if (a.kind === 'direct') dest.add('169.254.255.255');
    return { bind: a.address, dest: [...dest] };
  });
}

/**
 * UDP broadcast روی همه‌ی کارت‌ها. آدرس‌هایی که پاسخ دادند را برمی‌گرداند.
 * @param {{port:number, locals?:object[], targets?:{bind:string,dest:string[]}[], timeout?:number, discoveryPort?:number, skip?:string[]}} o
 */
function discover(o) {
  const { port, timeout = 1500, discoveryPort = DISCOVERY_PORT } = o;
  const targets = o.targets || targetsFor(o.locals || []);
  const skip = new Set(o.skip || (o.locals || []).map((a) => a.address));
  return new Promise((resolve) => {
    const found = new Set(), socks = [];
    const finish = () => { for (const s of socks) { try { s.close(); } catch {} } resolve([...found]); };
    if (!targets.length) return resolve([]);
    for (const t of targets) {
      let s;
      try { s = dgram.createSocket('udp4'); } catch { continue; }
      socks.push(s);
      s.on('error', () => {});
      s.on('message', (msg, r) => { if (String(msg) === ANSWER + port && !skip.has(r.address)) found.add(r.address); });
      s.bind({ address: t.bind, port: 0 }, () => {
        try { s.setBroadcast(true); } catch {}
        for (const d of t.dest) { try { s.send(Buffer.from(QUERY + port), discoveryPort, d, () => {}); } catch {} }
      });
    }
    setTimeout(finish, timeout);
  });
}

/** آدرس‌هایی که اسکن می‌شوند: /24 دور هر کارت (کابل مستقیم 169.254 اسکن نمی‌شود؛ آنجا UDP کار می‌کند) */
function scanCandidates(locals) {
  const mine = new Set(locals.map((a) => a.address));
  const out = new Set();
  for (const a of locals) {
    if (!usable(a) || a.kind === 'direct' || !/^\d+\.\d+\.\d+\.\d+$/.test(a.address)) continue;
    const p = a.address.split('.');
    let lo = 1, hi = 254;
    const mask = a.netmask && /^\d+\.\d+\.\d+\.\d+$/.test(a.netmask) ? ipToInt(a.netmask) : 0xffffff00;
    if (mask > 0xffffff00 >>> 0) {                         // زیرشبکه‌ی کوچک‌تر از /24 (مثلاً /26)
      const base = (ipToInt(a.address) & mask) >>> 0, bc = (base | (~mask >>> 0)) >>> 0;
      lo = (base & 255) + 1; hi = (bc & 255) - 1;
    }
    for (let i = lo; i <= hi; i++) { const ip = `${p[0]}.${p[1]}.${p[2]}.${i}`; if (!mine.has(ip)) out.add(ip); }
  }
  return [...out];
}

/** اسکن موازی؛ با اولین پاسخ درست (OK) یا رمز اشتباه (WRONG_CODE) متوقف می‌شود. */
async function scan({ locals, port, code, user, concurrency = 64, timeout = 700, alive = () => true }) {
  const list = scanCandidates(locals);
  let i = 0, hit = null;
  const worker = async () => {
    while (!hit && alive()) {
      const ip = list[i++]; if (!ip) return;
      const res = await probe(ip, port, code, user, timeout);
      if (res !== 'UNREACHABLE' && !hit) hit = { ip, res };
    }
  };
  await Promise.all(Array.from({ length: Math.min(concurrency, list.length) }, worker));
  return hit;
}

module.exports = { DISCOVERY_PORT, Responder, discover, scan, scanCandidates, targetsFor, broadcastOf };
