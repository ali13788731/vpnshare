'use strict';
// تنظیم/بازگردانی پراکسی سیستم تا مرورگرها و بیشتر برنامه‌ها از پل محلی (و در نتیجه از VPN دوست) استفاده کنند.
const { run } = require('./osnet');
const plat = process.platform;

const WIN_KEY = 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings';

async function winGet(name) {
  const r = await run('reg', ['query', WIN_KEY, '/v', name]);
  const m = new RegExp(name + '\\s+REG_(?:SZ|DWORD)\\s+(.*)$', 'mi').exec(r.out);
  return m ? m[1].trim() : null;
}
async function winNotify() {
  const ps = "$s='[DllImport(\"wininet.dll\")] public static extern bool InternetSetOption(IntPtr h,int o,IntPtr b,int l);';" +
    '$t=Add-Type -MemberDefinition $s -Name W -Namespace N -PassThru;' +
    '$t::InternetSetOption([IntPtr]::Zero,39,[IntPtr]::Zero,0)|Out-Null;$t::InternetSetOption([IntPtr]::Zero,37,[IntPtr]::Zero,0)|Out-Null';
  await run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', ps], 8000);
}

async function macServices() {
  const r = await run('networksetup', ['-listallnetworkservices']);
  return r.out.split('\n').slice(1).map((s) => s.trim()).filter((s) => s && !s.startsWith('*'));
}
const macParse = (out) => ({ on: /Enabled:\s*Yes/i.test(out), host: (/Server:\s*(.*)/.exec(out) || [])[1] || '', port: (/Port:\s*(\d+)/.exec(out) || [])[1] || '0' });

const gs = async (args) => (await run('gsettings', args)).out.trim().replace(/^'|'$/g, '');

/** وضعیت فعلی پراکسی سیستم: { enabled, server } (برای تشخیص پراکسیِ برنامه‌های VPN مثل v2rayN / Clash) */
async function read() {
  try {
    if (plat === 'win32') {
      const en = await winGet('ProxyEnable');
      return { enabled: en === '0x1' || en === '1', server: (await winGet('ProxyServer')) || '' };
    }
    if (plat === 'darwin') {
      for (const s of await macServices()) {
        for (const k of ['-getsocksfirewallproxy', '-getwebproxy']) {
          const p = macParse((await run('networksetup', [k, s])).out);
          if (p.on) return { enabled: true, server: `${p.host}:${p.port}` };
        }
      }
      return { enabled: false, server: '' };
    }
    const mode = await gs(['get', 'org.gnome.system.proxy', 'mode']);
    if (mode !== 'manual') return { enabled: false, server: '' };
    const socks = `${await gs(['get', 'org.gnome.system.proxy.socks', 'host'])}:${await gs(['get', 'org.gnome.system.proxy.socks', 'port'])}`;
    const http = `${await gs(['get', 'org.gnome.system.proxy.http', 'host'])}:${await gs(['get', 'org.gnome.system.proxy.http', 'port'])}`;
    return { enabled: true, server: socks.length > 3 && !socks.startsWith(':') && !/^:0$/.test(socks) ? socks : http };
  } catch { return { enabled: false, server: '' }; }
}

/** پراکسی سیستم را روی host:port می‌گذارد و پشتیبانِ حالت قبلی را برمی‌گرداند. */
async function apply(host, port) {
  const backup = { plat };
  try {
    if (plat === 'win32') {
      backup.enable = await winGet('ProxyEnable'); backup.server = await winGet('ProxyServer'); backup.override = await winGet('ProxyOverride');
      const set = (n, t, v) => run('reg', ['add', WIN_KEY, '/v', n, '/t', t, '/d', v, '/f']);
      await set('ProxyServer', 'REG_SZ', `${host}:${port}`);
      await set('ProxyOverride', 'REG_SZ', 'localhost;127.*;10.*;172.16.*;172.17.*;172.18.*;172.19.*;172.2*;172.30.*;172.31.*;192.168.*;<local>');
      await set('ProxyEnable', 'REG_DWORD', '1');
      await winNotify();
      return { ok: true, backup };
    }
    if (plat === 'darwin') {
      backup.services = {};
      for (const s of await macServices()) {
        backup.services[s] = {
          web: macParse((await run('networksetup', ['-getwebproxy', s])).out),
          secure: macParse((await run('networksetup', ['-getsecurewebproxy', s])).out),
          socks: macParse((await run('networksetup', ['-getsocksfirewallproxy', s])).out)
        };
        await run('networksetup', ['-setwebproxy', s, host, String(port)]);
        await run('networksetup', ['-setsecurewebproxy', s, host, String(port)]);
        await run('networksetup', ['-setsocksfirewallproxy', s, host, String(port)]);
      }
      return { ok: true, backup };
    }
    // لینوکس (GNOME و مشتق‌ها)
    const probe = await run('gsettings', ['get', 'org.gnome.system.proxy', 'mode']);
    if (!probe.ok) return { ok: false, manual: true };
    backup.mode = await gs(['get', 'org.gnome.system.proxy', 'mode']);
    for (const k of ['http', 'https', 'socks']) backup[k] = { host: await gs(['get', `org.gnome.system.proxy.${k}`, 'host']), port: await gs(['get', `org.gnome.system.proxy.${k}`, 'port']) };
    for (const k of ['http', 'https', 'socks']) {
      await run('gsettings', ['set', `org.gnome.system.proxy.${k}`, 'host', host]);
      await run('gsettings', ['set', `org.gnome.system.proxy.${k}`, 'port', String(port)]);
    }
    await run('gsettings', ['set', 'org.gnome.system.proxy', 'mode', 'manual']);
    return { ok: true, backup };
  } catch { return { ok: false }; }
}

async function restore(b) {
  if (!b || b.plat !== plat) return false;
  try {
    if (plat === 'win32') {
      const set = (n, t, v) => run('reg', ['add', WIN_KEY, '/v', n, '/t', t, '/d', v, '/f']);
      const del = (n) => run('reg', ['delete', WIN_KEY, '/v', n, '/f']);
      if (b.server != null) await set('ProxyServer', 'REG_SZ', b.server); else await del('ProxyServer');
      if (b.override != null) await set('ProxyOverride', 'REG_SZ', b.override); else await del('ProxyOverride');
      await set('ProxyEnable', 'REG_DWORD', b.enable === '0x1' || b.enable === '1' ? '1' : '0');
      await winNotify();
    } else if (plat === 'darwin') {
      for (const [s, v] of Object.entries(b.services || {})) {
        for (const [k, set, state] of [['web', '-setwebproxy', '-setwebproxystate'], ['secure', '-setsecurewebproxy', '-setsecurewebproxystate'], ['socks', '-setsocksfirewallproxy', '-setsocksfirewallproxystate']]) {
          const p = v[k];
          if (p.on && p.host) await run('networksetup', [set, s, p.host, p.port]); else await run('networksetup', [state, s, 'off']);
        }
      }
    } else {
      for (const k of ['http', 'https', 'socks']) if (b[k]) {
        await run('gsettings', ['set', `org.gnome.system.proxy.${k}`, 'host', b[k].host]);
        await run('gsettings', ['set', `org.gnome.system.proxy.${k}`, 'port', b[k].port || '0']);
      }
      await run('gsettings', ['set', 'org.gnome.system.proxy', 'mode', b.mode || 'none']);
    }
    return true;
  } catch { return false; }
}

module.exports = { read, apply, restore };
