(() => {
'use strict';
const API = window.hs, ST = window.HS_STRINGS, ICONS = window.HS_ICONS, QRG = window.HSQR;

let S = null;                       // آخرین وضعیت از پردازش اصلی
const ui = { route: 'splash', hostTab: 'status', modal: null, tut: 0, code: '', addr: '', enter: true, showPw: false, camErr: null };
let lastSide = '', lastMain = '', lastModalKey = '';

/* ───────── ابزارها ───────── */
const lang = () => (S ? S.prefs.lang : 'fa');
const isFa = () => lang() === 'fa';
const t = (k) => (ST[lang()][k] !== undefined ? ST[lang()][k] : (ST.en[k] !== undefined ? ST.en[k] : k));
const L = (fa, en) => (isFa() ? fa : en);
const lst = (k) => ST.lists[k][lang()];
const nf = (x) => (isFa() ? String(x).replace(/\d/g, (d) => '۰۱۲۳۴۵۶۷۸۹'[d]) : String(x));
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const ic = (n, c = '') => `<svg class="ico ${c}" viewBox="0 0 24 24" aria-hidden="true">${ICONS[n] || ''}</svg>`;
const bytes = (n) => { const u = isFa() ? ['بایت', 'کیلوبایت', 'مگابایت', 'گیگابایت'] : ['B', 'KB', 'MB', 'GB']; let i = 0, v = n; while (v >= 1024 && i < 3) { v /= 1024; i++; } return nf(i === 0 ? Math.round(v) : v.toFixed(v < 10 ? 1 : 0).replace(/\.0$/, '')) + ' ' + u[i]; };
const dur = (ms) => { const s = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60; const p = (n) => String(n).padStart(2, '0'); return nf(h ? `${h}:${p(m)}:${p(x)}` : `${p(m)}:${p(x)}`); };
const prettyCode = (c) => c.replace(/(\d{4})(?=\d)/, '$1  ');
const tabOf = (r) => (r === 'menu' || r.startsWith('m-') ? 'menu' : r === 'help' || r.startsWith('h-') ? 'help' : 'home');

/* ───────── اجزای مشترک ───────── */
const parentOf = (r) => ({ host: 'home', receive: 'home', connect: (S && S.flow.s === 'done') ? 'home' : 'receive', scan: 'receive' }[r] || (r.startsWith('m-') ? 'menu' : r.startsWith('h-') ? 'help' : 'home'));
const top = (title, back = true, right = '') => `<div class="top">${back ? `<button class="icon-btn" data-act="back" aria-label="${esc(t('back'))}">${ic('back', 'flip')}</button>` : ''}<h1>${esc(title)}</h1>${right}</div>`;
const badge = (icon, tone = '') => `<div class="badge ${tone}">${ic(icon)}</div>`;
const chip = (txt, tone = '') => `<span class="chip ${tone}">${esc(txt)}</span>`;
const sw = (key, on, dis = false) => `<button class="sw ${on ? 'on' : ''}" role="switch" aria-checked="${!!on}" data-act="toggle" data-key="${key}" ${dis ? 'disabled' : ''}></button>`;
const navCard = (icon, title, desc, to, tone = 'g') => `<div class="card click row" data-act="go" data-to="${to}" role="button" tabindex="0">${badge(icon, tone)}<div class="grow"><b>${esc(title)}</b><small>${esc(desc)}</small></div>${ic('chevron', 'chev flip')}</div>`;
const toggleRow = (key, icon, title, desc, dis = false, extra = '') => `<div class="card"><div class="row">${badge(icon)}<div class="grow"><b>${esc(title)}</b><small>${esc(desc)}</small></div>${sw(key, S.prefs[key], dis)}</div>${extra}</div>`;
const noteBox = (txt, cls = '', icon = 'info') => `<div class="note ${cls}">${ic(icon)}<div>${esc(txt)}</div></div>`;
const busy = () => S.host.running ? 'host' : (['working', 'needwifi', 'done'].includes(S.flow.s) ? 'conn' : '');
const netLabel = (k) => ({ wifi: t('netWifi'), ethernet: t('netEthernet'), hotspot: t('netHotspot'), usb: t('netUsb'), direct: t('netDirect') }[k] || t('netOther'));
const vpnNow = () => (S.host.running ? S.host.vpn : (S.env.vpn || (S.prefs.upstream.enabled && !!S.prefs.upstream.host)));

/* ───────── خانه ───────── */
function viewHome() {
  const h = S.host, f = S.flow;
  let sess = '';
  if (h.running) sess += `<div class="session share" data-act="go" data-to="host" role="button" tabindex="0">${badge('tether')}<div class="grow"><b>${t('sharing')}</b><small>${nf(h.clients)} ${t('devices')} · ${ic('up')} ${bytes(h.up)} · ${ic('down')} ${bytes(h.down)}</small></div>${ic('chevron', 'chev flip')}</div>`;
  if (f.s === 'done') sess += `<div class="session get" data-act="go" data-to="connect" role="button" tabindex="0">${badge('shield')}<div class="grow"><b>${t('connected')}${f.host ? ' · ' + esc(f.host) : ''}</b><small>${t('duration')} ${dur(Date.now() - f.since)} · ${ic('down')} ${bytes(S.stats.down)}</small></div>${ic('chevron', 'chev flip')}</div>`;
  if (f.s === 'working' || f.s === 'needwifi') sess += `<div class="session get" data-act="go" data-to="connect" role="button" tabindex="0">${badge('refresh')}<div class="grow"><b>${t('connectingTo')} ${esc(f.host || '')}</b><small>${esc(f.s === 'needwifi' ? t('wgTitle') : '…')}</small></div>${ic('chevron', 'chev flip')}</div>`;
  return `<div class="page">
    <div class="welcome"><h1>${t('hello')}</h1><p>${t('tagline')}</p></div>
    <h2 style="margin-top:22px">${t('chooseRole')}</h2>${sess}
    <div class="heroes">
      <button class="hero share" data-act="go" data-to="host"><div class="big">${ic('share')}</div><b>${t('shareTitle')}</b><span>${t('shareDesc')}</span><div class="go">${ic('chevron', 'flip')}</div></button>
      <button class="hero get" data-act="go" data-to="receive"><div class="big">${ic('download')}</div><b>${t('receiveTitle')}</b><span>${t('receiveDesc')}</span><div class="go">${ic('chevron', 'flip')}</div></button>
    </div></div>`;
}

/* ───────── اشتراک VPN (میزبان) ───────── */
function viewHost() {
  const h = S.host, run = h.running, tab = ui.hostTab;
  const orbCls = run ? 'ok live' : 'idle';
  let body = '';
  if (tab === 'status') body = hostStatus(); else if (tab === 'connect') body = hostConnect(); else body = hostDevices();
  const blocked = S.flow.s !== 'idle' && S.flow.s !== 'failed';
  return `<div class="page">${top(t('shareHeader'))}
    <div class="stage compact"><div class="orb ${orbCls}"><i></i><i></i><i></i><div class="core">${ic(run ? 'tether' : 'power')}</div></div></div>
    <div class="big-title">${run ? t('sharing') : t('hostTitle')}</div>
    <p class="big-sub">${run ? `${nf(h.clients)} ${t('devices')}` : t('tagline')}</p>
    ${blocked ? `<div style="margin-top:18px">${noteBox(t('ownVpnBusy'), '', 'error')}</div>` : ''}
    <div style="height:18px"></div>
    <div class="seg"><button class="${tab === 'status' ? 'on' : ''}" data-act="hostTab" data-tab="status">${ic('doneall')}${t('tabStatus')}</button><button class="${tab === 'connect' ? 'on' : ''}" data-act="hostTab" data-tab="connect">${ic('qr')}${t('tabConnect')}</button><button class="${tab === 'devices' ? 'on' : ''}" data-act="hostTab" data-tab="devices">${ic('people')}${t('tabDevices')}${run && h.clients ? ' (' + nf(h.clients) + ')' : ''}</button></div>
    ${body}
    ${h.error ? `<div style="margin-top:14px">${noteBox(h.error === 'PORT_BUSY' ? t('hostPortBusy') : h.error, '', 'error')}</div>` : ''}
    <div class="dock"><button class="btn ${run ? 'danger' : 'primary'}" data-act="hostToggle" ${blocked && !run ? 'disabled' : ''}>${ic(run ? 'power' : 'play')}${run ? t('stopSharingBtn') : t('startShare')}</button></div></div>`;
}

function hostStatus() {
  const h = S.host, run = h.running, net = run ? h.network : S.env.onNetwork;
  const kind = run ? h.ifaceKind : (S.env.addrs[0] || {}).kind, ip = run ? h.ip : (S.env.addrs[0] || {}).address;
  const vpn = vpnNow();
  const det = S.env.detectedProxy && !S.prefs.upstream.enabled ? `<div class="card row" style="margin-top:12px">${badge('link', 'warn')}<div class="grow"><b>${t('proxyDetected')}</b><small class="mono">${esc(S.env.detectedProxy)}</small></div><button class="btn sm" data-act="useDetected">${t('useDetected')}</button></div>` : '';
  return `<div class="stack">
    <div class="card row">${badge('wifi', net ? 'ok' : 'warn')}<div class="grow"><b>${t('stepNetwork')}</b><small>${net ? esc(netLabel(kind)) + (ip ? ' · <span class="mono">' + esc(ip) + '</span>' : '') : t('netOff')}</small></div>${net ? chip(t('statusOk'), 'ok') : `<button class="btn sm" data-act="openWifi">${t('openNet')}</button>`}</div>
    <div class="card row">${badge('shield', vpn ? 'ok' : 'warn')}<div class="grow"><b>${t('stepVpn')}</b><small>${vpn ? (h.vpnKind === 'proxy' || (!run && S.prefs.upstream.enabled) ? t('vpnProxyOn') : t('vpnOn')) : t('vpnOff')}</small></div>${vpn ? chip(t('statusOk'), 'ok') : `<button class="btn sm" data-act="openVpn">${t('fixOpen')}</button>`}</div>
    ${det}
    ${vpn ? '' : noteBox(t('vpnNote'), '', 'error')}
    ${S.prefs.upstream.enabled ? noteBox(t('upNoUdp'), 'info') : ''}
  </div>`;
}

function codeDigits(code, cur = -1) {
  return `<div class="digits">${code.split('').map((d, i) => `<span class="${i === 3 ? 'gap' : ''}">${d}</span>`).join('')}</div>`;
}

const cableCard = () => `<div class="card click row" data-act="cableModal" role="button" tabindex="0">${badge('link', 'g')}<div class="grow"><b>${t('cableCard')}</b><small>${t('cableCardSub')}</small></div>${ic('chevron', 'chev flip')}</div>`;
function addrList() {
  const h = S.host, list = (h.running ? h.addrs : S.env.addrs.filter((a) => a.kind !== 'vpn' && a.kind !== 'virtual')) || [];
  return `<div class="card"><b>${t('addrTitle')}</b>${list.length ? list.map((a) => `<div class="kv"><span>${esc(netLabel(a.kind))}</span><b class="mono">${esc(a.address)}${h.running ? ':' + h.port : ''}</b></div>`).join('') : `<small>${t('addrNone')}</small>`}${h.running ? `<small style="display:block;margin-top:6px">${h.discoverable ? t('discOn') : t('discOff')}</small>` : ''}</div>`;
}

function hostConnect() {
  const h = S.host, run = h.running, o = S.offer, code = S.prefs.code;
  const qr = run && S.uri
    ? `<div class="qr-box">${QRG.toSvg(S.uri, { id: 'qgx' })}<div class="qr-logo"><span>${ic('tether')}</span></div></div>`
    : `<div class="qr-empty">${t('qrAfterStart')}</div>`;
  const ssid = o.ssid;
  return `<div class="connect-grid">
    <div class="card qr-card">${qr}<p class="sub" style="margin:12px 0 0">${run ? t('scanHint') : ''}</p></div>
    <div class="stack">
      <div class="card"><div class="row"><div class="grow"><b>${t('codeLabel')}</b></div><button class="btn sm" data-act="newCode">${ic('refresh')}${t('newCode')}</button></div>
        ${codeDigits(code)}
        <div class="actions" style="margin-top:6px"><button class="btn sm" data-act="copy" data-text="${esc(code)}">${ic('copy')}${t('copy')}</button><button class="btn sm" data-act="copy" data-text="${esc(S.uri || '')}" ${S.uri ? '' : 'disabled'}>${ic('link')}${t('copyLink')}</button></div></div>
      <div class="card"><div class="kv"><span>${t('hostAddress')}</span><b>${esc(o.ip || '—')}${run ? ':' + h.port : ''}</b></div>
        <div class="kv"><span>${t('hostNetName')}</span><b>${esc(ssid || '—')}</b></div></div>
      <div class="card click row" data-act="hotspotModal" role="button" tabindex="0">${badge('wifi')}<div class="grow"><b>${t('hotspotDetails')}</b><small>${esc(ssid ? ssid : t('hostHotspotHint'))}</small></div>${ic('edit', 'chev')}</div>
      ${addrList()}
      ${cableCard()}
      ${noteBox(t('sameNetNote'), 'info')}
      ${S.env.hasFirewall ? `<div class="card row">${badge('firewall')}<div class="grow"><b>${t('openFirewall')}</b><small>${t('firewallNote')}</small></div><button class="btn sm" data-act="firewall">${t('fixOpen')}</button></div>` : ''}
      <div class="card row">${badge('tether')}<div class="grow"><b>${t('openHotspot')}</b><small>${t('reqHotspotDesc')}</small></div><button class="btn sm" data-act="openHotspot">${t('fixOpen')}</button></div>
    </div></div>`;
}

function hostDevices() {
  const h = S.host;
  const stats = `<div class="card row" style="margin-bottom:12px"><div class="stat">${ic('up')}<b>${bytes(h.up)}</b><small>${t('upload')}</small></div><div class="stat">${ic('down')}<b>${bytes(h.down)}</b><small>${t('download')}</small></div><div class="stat">${ic('people')}<b>${nf(h.clients)}</b><small>${t('devices')}</small></div></div>`;
  if (!h.running || !h.devices.length) return stats + `<div class="card" style="text-align:center;color:var(--muted)">${t('waitingDevices')}</div>`;
  return stats + `<div class="stack">${h.devices.map((d) => `<div class="card row">${badge('phone', 'ok')}<div class="grow"><b>${esc(d.name)}</b><small class="mono">${esc(d.ip)} · ${dur(Date.now() - d.since)}</small></div>${chip(d.active ? t('active') : t('inactive'), d.active ? 'ok' : '')}</div>`).join('')}</div>`;
}

/* ───────── دریافت VPN ───────── */
function viewReceive() {
  const sharing = S.host.running;
  return `<div class="page">${top(t('receiveHeader'))}
    <div class="stage"><div class="orb live"><i></i><i></i><i></i><div class="core">${ic('computer')}</div></div></div>
    <div class="big-title">${esc(S.env.deviceName)}</div><p class="big-sub">${t('recvIntro')}</p>
    ${sharing ? `<div style="margin-top:18px">${noteBox(t('recvSharingBlocks'), '', 'error')}</div>` : ''}
    <div class="stack" style="margin-top:26px;max-width:560px;margin-inline:auto">
      <div class="card click row" data-act="codeModal" role="button" tabindex="0">${badge('keyboard', 'g')}<div class="grow"><b>${t('enterCode')}</b><small>${t('codeSub')}</small></div>${ic('chevron', 'chev flip')}</div>
      <div class="card click row" data-act="go" data-to="scan" role="button" tabindex="0">${badge('scan', 'g')}<div class="grow"><b>${t('scanQr')}</b><small>${t('helpMethodQrDesc')}</small></div>${ic('chevron', 'chev flip')}</div>
      <div class="card click row" data-act="linkModal" role="button" tabindex="0">${badge('link', 'g')}<div class="grow"><b>${t('pasteLink')}</b><small>${t('linkSub')}</small></div>${ic('chevron', 'chev flip')}</div>
      ${cableCard()}
    </div></div>`;
}

/* ───────── اتصال (جریان دریافت) ───────── */
const STAGES = [['WIFI', 'stageWifi'], ['VERIFY', 'stageVerify'], ['TUNNEL', 'stageTunnel']];
function reasonText(f) {
  const exp = f.expected || t('wgUnknownName');
  switch (f.reason) {
    case 'WRONG_NETWORK': return L(`الان به «${f.current}» وصلی؛ باید به «${exp}» وصل شوی.`, `You’re on “${f.current}”; you need to join “${exp}”.`);
    case 'NOT_HOST': return L('به شبکه وصلی اما میزبان پیدا نشد. مطمئن شو میزبان «شروع اشتراک» را زده و روی همین شبکه است.', 'You’re online but the host wasn’t found. Make sure it tapped Start sharing and is on this network.');
    case 'JOIN_FAILED': return L('اتصال خودکار به وای‌فای انجام نشد. دستی وصل شو.', 'Joining automatically failed. Please join it yourself.');
    default: return L('به هیچ شبکه‌ای وصل نیستی. وای‌فای را روشن کن و به شبکه‌ی زیر وصل شو.', 'You’re not on any network. Turn on Wi-Fi and join the network below.');
  }
}
const ERR = { WRONG_CODE: 'errCode', UNREACHABLE: 'errUnreach', ENGINE: 'errNative', HOST_STOPPED: 'errHostStopped', WIFI_LOST: 'errWifiLost' };

function viewConnect() {
  const f = S.flow;
  if (f.s === 'idle') return viewReceive();
  if (f.s === 'working') {
    const idx = STAGES.findIndex((x) => x[0] === f.stage);
    return `<div class="page">${top(t('receiveHeader'), false)}
      <div class="stage"><div class="orb live"><i></i><i></i><i></i><div class="core">${ic('refresh', 'spin')}</div></div></div>
      <div class="big-title">${t('connectingTo')} ${esc(f.host || '')}</div>
      <div class="card steps" style="max-width:480px;margin:22px auto 0">${STAGES.map(([k, key], i) => `<div class="step ${i < idx ? 'done' : i === idx ? 'on' : ''}">${badge(i < idx ? 'checkcircle' : i === idx ? 'refresh' : 'timer', i < idx ? 'ok' : i === idx ? 'g' : '')}<span>${t(key)}</span></div>`).join('')}</div>
      <div class="actions"><button class="btn" data-act="cancelConn">${t('cancel')}</button></div></div>`;
  }
  if (f.s === 'needwifi') {
    return `<div class="page">${top(t('wgTitle'), false)}
      <div class="stage"><div class="orb live"><i></i><i></i><i></i><div class="core">${ic('wifi')}</div></div></div>
      <div class="card" style="max-width:560px;margin:0 auto">
        <p style="margin:0 0 12px">${esc(reasonText(f))}</p>
        <div class="kv"><span>${t('wgNetwork')}</span><b>${esc(f.expected || t('wgUnknownName'))}</b></div>
        ${f.psk ? `<div class="kv"><span>${t('wgPassword')}</span><span class="row" style="gap:8px"><b class="mono">${ui.showPw ? esc(f.psk) : '••••••••'}</b><button class="icon-btn" style="width:34px;height:34px;font-size:18px" data-act="showPw">${ic(ui.showPw ? 'eyeoff' : 'eye')}</button><button class="btn sm" data-act="copy" data-text="${esc(f.psk)}">${ic('copy')}${t('wgCopy')}</button></span></div>` : ''}
        ${!f.expected ? `<p class="sub" style="margin-top:10px">${t('wgAskName')}</p>` : ''}
        <p class="sub" style="margin-top:12px">${ic('refresh', 'spin')} ${t('wgWaiting')}</p></div>
      <div class="actions"><button class="btn primary" data-act="openWifi">${ic('wifi')}${t('openWifiSettings')}</button>${f.hasKey ? `<button class="btn" data-act="retryJoin">${t('wgRetryAuto')}</button>` : ''}<button class="btn" data-act="cancelConn">${t('cancel')}</button></div></div>`;
  }
  if (f.s === 'failed') {
    return `<div class="page">${top(t('receiveHeader'), false)}
      <div class="stage"><div class="orb err live"><i></i><i></i><i></i><div class="core">${ic('error')}</div></div></div>
      <div class="big-title">${t('failedTitle')}</div><p class="big-sub">${t(ERR[f.error] || 'errUnreach')}</p>
      <div class="actions"><button class="btn primary" data-act="retryLast">${ic('refresh')}${t('retry')}</button><button class="btn" data-act="failBack">${t('back')}</button></div></div>`;
  }
  // done
  const addr = `127.0.0.1:${f.port}`;
  return `<div class="page">${top(t('receiveHeader'), true)}
    <div class="stage"><div class="orb ok live"><i></i><i></i><i></i><div class="core">${ic('shield')}</div></div></div>
    <div class="big-title">${t('connected')}</div><p class="big-sub">${f.host ? esc(f.host) : ''}</p>
    <div class="card row" style="max-width:560px;margin:22px auto 0"><div class="stat"><small>${t('duration')}</small><b>${dur(Date.now() - f.since)}</b></div><div class="stat">${ic('down')}<b>${bytes(S.stats.down)}</b><small>${t('download')}</small></div><div class="stat">${ic('up')}<b>${bytes(S.stats.up)}</b><small>${t('upload')}</small></div></div>
    <div class="stack" style="max-width:560px;margin:14px auto 0">
      ${noteBox(f.proxySet ? t('doneProxySet') : f.proxyManual ? t('doneProxyManual') : t('doneProxyOff'), f.proxySet ? 'info' : '', f.proxySet ? 'checkcircle' : 'info')}
      <div class="card row">${badge('dns')}<div class="grow"><b>${t('localProxy')}</b><small class="mono">${addr} · SOCKS5 / HTTP</small></div><button class="btn sm" data-act="copy" data-text="${addr}">${ic('copy')}${t('copy')}</button></div>
      <p class="sub" style="text-align:center">${t('connectedKeepsRunning')}</p></div>
    <div class="actions"><button class="btn danger" data-act="disconnect">${ic('power')}${t('disconnect')}</button></div></div>`;
}

/* ───────── اسکن QR ───────── */
function viewScan() {
  const canDecode = !!(window.jsQR || ('BarcodeDetector' in window));
  return `<div class="page">${top(t('scanTitle'))}
    <div class="cam"><video id="cam" autoplay playsinline muted></video><div class="frame"></div>${ui.camErr || !canDecode ? `<div class="msg"><div>${ic('camera')}<p>${esc(!canDecode ? t('scanNoLib') : t('scanNoCam'))}</p></div></div>` : ''}</div>
    <p class="big-sub" style="margin-top:16px">${t('scanPrompt')}</p>
    <div class="actions"><button class="btn" data-act="scanFile">${ic('image')}${L('انتخاب عکس QR', 'Choose a QR image')}</button><button class="btn" data-act="codeModal">${ic('keyboard')}${t('enterCode')}</button></div>
    <input type="file" id="qrfile" accept="image/*" hidden></div>`;
}

/* ───────── منو ───────── */
function viewMenu() {
  return `<div class="page">${top(t('menuTitle'), false)}
    <div class="stack">
      ${navCard('doneall', t('setupTitle'), t('menuSetupDesc'), 'm-setup')}
      ${navCard('share', t('menuShare'), t('menuShareDesc'), 'm-share')}
      ${navCard('download', t('menuRecv'), t('menuRecvDesc'), 'm-recv')}
      ${navCard('palette', t('secLook'), t('menuLookDesc'), 'm-look')}
      ${navCard('tune', t('menuGeneral'), t('menuGeneralDesc'), 'm-general')}
      ${navCard('security', t('privacyTitle'), t('privacyIntro'), 'm-privacy')}
      ${navCard('info', t('aboutTitle'), t('designedBy'), 'm-about')}
    </div></div>`;
}

function reqRow(icon, title, desc, ok, act = '', warnLabel = '') {
  return `<div class="card row">${badge(icon, ok ? 'ok' : 'warn')}<div class="grow"><b>${esc(title)}</b><small>${esc(desc)}</small></div>${ok ? chip(t('statusOk'), 'ok') : (act ? `<button class="btn sm" data-act="${act}">${warnLabel || t('fixOpen')}</button>` : chip(t('statusNo'), 'warn'))}</div>`;
}
function viewSetup() {
  const net = S.env.onNetwork, vpn = vpnNow(), hotspot = S.env.addrs.some((a) => a.kind === 'hotspot');
  const cam = ui.camOk;
  const all = net && vpn;
  return `<div class="page">${top(t('setupTitle'))}
    <p class="sub" style="margin:0 6px 6px">${t('setupIntro')}</p>
    ${all ? `<div style="margin-top:12px">${noteBox(t('setupAllReady'), 'info', 'checkcircle')}</div>` : ''}
    <h2>${t('setupReceiverTitle')}</h2><div class="stack">
      ${reqRow('wifi', t('reqNet'), t('reqNetDesc'), net, 'openWifi')}
      ${reqRow('link', t('reqSysProxy'), t('reqSysProxyDesc'), S.prefs.setSystemProxy, 'enableProxy', t('fixTurnOn'))}
      ${reqRow('camera', t('reqCamera'), t('reqCameraDesc'), cam === true)}
    </div>
    <h2>${t('setupHostTitle')}</h2><div class="stack">
      ${reqRow('wifi', t('reqNet'), t('reqNetDesc'), net, 'openWifi')}
      ${reqRow('shield', t('reqVpn'), t('reqVpnDesc'), vpn, 'openVpn')}
      ${reqRow('tether', t('reqHotspot'), t('reqHotspotDesc'), hotspot, 'openHotspot')}
      ${S.env.hasFirewall ? reqRow('firewall', t('reqFirewall'), t('reqFirewallDesc'), false, 'firewall') : ''}
    </div></div>`;
}

function viewShareSettings() {
  const p = S.prefs, u = p.upstream, trusted = Object.keys(p.trusted || {}).length;
  const ifaces = [['auto', t('ifaceAuto')], ...S.env.addrs.map((a) => [a.name, `${a.name} · ${a.address}`])];
  const det = S.env.detectedProxy && !u.enabled ? `<div class="row" style="margin-top:12px"><small class="grow">${t('proxyDetected')} <span class="mono">${esc(S.env.detectedProxy)}</span></small><button class="btn sm" data-act="useDetected">${t('useDetected')}</button></div>` : '';
  return `<div class="page">${top(t('menuShare'))}<div class="stack">
    <div class="card"><div class="row">${badge('key')}<div class="grow"><b>${t('codeLabel')}</b><small class="mono">${prettyCode(p.code)}</small></div><button class="btn sm" data-act="newCode">${ic('refresh')}${t('regen')}</button></div><p class="sub" style="margin:8px 0 0">${t('regenDesc')}</p></div>
    ${toggleRow('autoStart', 'play', t('autoStart'), t('autoStartDesc'))}
    ${toggleRow('autoApprove', 'people', t('autoApprove'), t('autoApproveDesc'))}
    <div class="card row" ><div class="grow"><b>${t('forgetTrusted')}</b><small>${nf(trusted)} ${t('devices')}</small></div><button class="btn sm" data-act="clearTrusted" ${trusted ? '' : 'disabled'}>${ic('block')}${t('forgetTrusted').split(' ')[0]}</button></div>
    <div class="card"><div class="row">${badge('lan')}<div class="grow"><b>${t('ifaceTitle')}</b><small>${t('ifaceDesc')}</small></div></div>
      <label class="field"><select data-pref="shareIface">${ifaces.map(([v, l]) => `<option value="${esc(v)}" ${p.shareIface === v ? 'selected' : ''}>${esc(l)}</option>`).join('')}</select></label></div>
    <div class="card click row" data-act="hotspotModal" role="button" tabindex="0">${badge('wifi')}<div class="grow"><b>${t('hotspotDetails')}</b><small>${esc(p.apSsid || t('hotspotDetailsDesc'))}</small></div>${ic('edit', 'chev')}</div>
    ${toggleRow('autoHotspot', 'tether', t('autoHotspot'), t('autoHotspotDesc'), !S.env.canHotspot)}
    <div class="card"><div class="row">${badge('shield')}<div class="grow"><b>${t('upstreamTitle')}</b><small>${t('upstreamDesc')}</small></div><button class="sw ${u.enabled ? 'on' : ''}" role="switch" data-act="upToggle"></button></div>
      ${u.enabled ? `<div class="two-3"><label class="field"><span>${t('upHost')}</span><input type="text" data-up="host" value="${esc(u.host)}"></label><label class="field"><span>${t('upPort')}</span><input type="number" data-up="port" value="${esc(u.port)}"></label></div>
        <label class="field"><span>${t('upType')}</span><select data-up="type"><option value="socks5" ${u.type === 'socks5' ? 'selected' : ''}>SOCKS5</option><option value="http" ${u.type === 'http' ? 'selected' : ''}>HTTP</option></select></label>
        <div class="two"><label class="field"><span>${t('upUser')}</span><input type="text" data-up="user" value="${esc(u.user)}"></label><label class="field"><span>${t('upPass')}</span><input type="password" data-up="pass" value="${esc(u.pass)}"></label></div>
        <p class="sub" style="margin-top:10px">${t('upNoUdp')}</p>` : ''}${det}</div>
  </div></div>`;
}

function viewRecvSettings() {
  const p = S.prefs;
  return `<div class="page">${top(t('menuRecv'))}<div class="stack">
    ${toggleRow('setSystemProxy', 'link', t('setSysProxy'), t('setSysProxyDesc'))}
    <div class="card"><div class="row">${badge('dns')}<div class="grow"><b>${t('localPort')}</b><small>${t('localPortDesc')}</small></div><input type="number" data-pref="localPort" value="${esc(p.localPort)}" style="width:120px"></div></div>
  </div></div>`;
}

function viewLook() {
  const p = S.prefs;
  const o = (key, cur, items) => `<div class="opt">${items.map(([v, l, i]) => `<button class="${cur === v ? 'on' : ''}" data-act="pref" data-key="${key}" data-val="${v}">${i ? ic(i) : ''}${esc(l)}</button>`).join('')}</div>`;
  return `<div class="page">${top(t('secLook'))}
    <h2>${t('theme')}</h2><div class="card">${o('theme', p.theme, [['system', t('themeSystem'), 'monitor'], ['light', t('themeLight'), 'bulb'], ['dark', t('themeDark'), 'power']])}</div>
    <h2>${t('language')}</h2><div class="card">${o('lang', p.lang, [['fa', t('langFa'), 'language'], ['en', t('langEn'), 'language']])}</div></div>`;
}

function viewGeneral() {
  return `<div class="page">${top(t('menuGeneral'))}<div class="stack">
    ${toggleRow('keepAwake', 'timer', t('keepOn'), t('keepOnDesc'))}
    ${toggleRow('closeToTray', 'tray', t('battery'), t('batteryDesc'))}
    ${toggleRow('launchAtLogin', 'rocket', t('launchAtLogin'), t('launchAtLoginDesc'))}
    ${toggleRow('startHidden', 'tray', t('startHidden'), t('startHiddenDesc'))}
    ${toggleRow('tutorialAtStart', 'bulb', t('tutAtStart'), t('tutAtStartDesc'))}
    <div class="card click row" data-act="tutorial" role="button" tabindex="0">${badge('playcircle', 'g')}<div class="grow"><b>${t('tutView')}</b><small>${t('tutViewDesc')}</small></div>${ic('chevron', 'chev flip')}</div>
  </div></div>`;
}

function viewPrivacy() { return `<div class="page">${top(t('privacyTitle'))}<div class="card"><div class="row" style="align-items:flex-start">${badge('security', 'g')}<div class="grow"><b>${t('privacyIntro')}</b><p style="margin:8px 0 0;color:var(--muted)">${t('privacy')}</p></div></div></div></div>`; }

function viewAbout() {
  return `<div class="page">${top(t('aboutTitle'))}<div class="stage"><div class="orb live"><i></i><i></i><i></i><div class="core">${ic('tether')}</div></div></div>
    <div class="big-title">${t('appName')}</div><p class="big-sub">${t('tagline')}</p>
    <div class="card" style="max-width:480px;margin:22px auto 0"><div class="kv"><span>${t('version')}</span><b>${nf(S.env.version)}</b></div><div class="kv"><span>${L('سیستم', 'System')}</span><b>${esc(({ win32: 'Windows', darwin: 'macOS', linux: 'Linux' })[S.env.platform] || S.env.platform)}</b></div><div class="kv"><span>${L('نام این دستگاه', 'This device')}</span><b>${esc(S.env.deviceName)}</b></div></div>
    <p class="sub" style="text-align:center;margin-top:18px">${t('designedBy')}</p></div>`;
}

/* ───────── راهنما ───────── */
function viewHelp() {
  const G = window.HS_GUIDE_GROUPS[lang()], order = ['start', 'pc', 'phone', 'pages'];
  const sec = (g) => `<h3 class="sec">${esc(G[g])}</h3>${window.HS_GUIDES.filter((x) => x.group === g).map((x) => navCard(x.icon, x[lang()].title, x[lang()].desc, 'h-g-' + x.id)).join('')}`;
  return `<div class="page">${top(t('howTitle'), false)}<div class="stack">
    ${order.map(sec).join('')}
    <h3 class="sec">${esc(G.fix)}</h3>
    ${navCard('error', t('helpFaqTitle'), '', 'h-faq')}
    <div class="card click row" data-act="tutorial" role="button" tabindex="0">${badge('playcircle', 'g')}<div class="grow"><b>${t('tutView')}</b><small>${t('tutViewDesc')}</small></div>${ic('chevron', 'chev flip')}</div></div></div>`;
}
/** صفحه‌ی یک راهنما با قالب ثابت: چه لازم است ← مراحل ← اگر کار نکرد */
function viewGuide(g) {
  const d = g[lang()], H = { need: L('چه لازم است', 'What you need'), steps: L('مراحل', 'Steps'), fail: L('اگر کار نکرد', 'If it does not work') };
  const bullets = (a) => `<ul class="bul">${a.map((x) => `<li>${esc(x)}</li>`).join('')}</ul>`;
  return `<div class="page">${top(d.title)}<p class="sub" style="max-width:640px">${esc(d.intro)}</p><div class="stack" style="max-width:720px">
    ${d.need.length ? `<div class="card"><div class="row">${badge('checkcircle', 'g')}<b>${H.need}</b></div>${bullets(d.need)}</div>` : ''}
    <div class="card"><div class="row">${badge('doneall', 'g')}<b>${H.steps}</b></div>${olist(d.steps)}</div>
    ${d.fail.length ? `<div class="card"><div class="row">${badge('error', 'warn')}<b>${H.fail}</b></div>${bullets(d.fail)}</div>` : ''}
    ${g.go ? `<button class="btn primary" data-act="go" data-to="${g.go}">${esc(g.goLabel[lang()])}</button>` : ''}
  </div></div>`;
}
const olist = (items) => `<div class="list-steps">${items.map((x, i) => `<div><span class="num">${nf(i + 1)}</span><span>${esc(x)}</span></div>`).join('')}</div>`;
function viewHelpPage(r) {
  if (r.startsWith('h-g-')) { const g = window.HS_GUIDES.find((x) => 'h-g-' + x.id === r); if (g) return viewGuide(g); }
  if (r === 'h-which') return `<div class="page">${top(t('helpWhichTitle'))}<div class="menu-grid">
    <div class="card"><div class="row">${badge('share', 'g')}<b>${t('helpHostCardTitle')}</b></div><p style="color:var(--muted)">${t('helpHostCardBody')}</p><button class="btn sm" data-act="go" data-to="host">${t('helpGoHost')}</button></div>
    <div class="card"><div class="row">${badge('download', 'g')}<b>${t('helpClientCardTitle')}</b></div><p style="color:var(--muted)">${t('helpClientCardBody')}</p><button class="btn sm" data-act="go" data-to="receive">${t('helpGoClient')}</button></div></div></div>`;
  if (r === 'h-methods') return `<div class="page">${top(t('helpMethodsTitle'))}<div class="stack">
    <div class="card row">${badge('keyboard', 'g')}<div class="grow"><b>${t('helpMethodRadar')}</b><small>${t('helpMethodRadarDesc')}</small></div></div>
    <div class="card row">${badge('scan', 'g')}<div class="grow"><b>${t('helpMethodQr')}</b><small>${t('helpMethodQrDesc')}</small></div></div>
    <div class="card row">${badge('link', 'g')}<div class="grow"><b>${t('helpMethodCode')}</b><small>${t('helpMethodCodeDesc')}</small></div></div></div></div>`;
  if (r === 'h-steps') return `<div class="page">${top(t('helpStepsTitle'))}<div class="menu-grid">
    <div class="card"><div class="row">${badge('share', 'g')}<b>${t('helpHostCardTitle')}</b></div>${olist(lst('helpHost'))}</div>
    <div class="card"><div class="row">${badge('download', 'g')}<b>${t('helpClientCardTitle')}</b></div>${olist(lst('helpClient'))}</div></div></div>`;
  if (r === 'h-wifi') return `<div class="page">${top(t('helpWifiTitle'))}<div class="card">${olist(lst('helpWifiBody'))}</div></div>`;
  return `<div class="page">${top(t('helpFaqTitle'))}<div class="stack">${ST.faq[lang()].map(([q, a]) => `<div class="card"><b>${esc(q)}</b><p style="margin:6px 0 0;color:var(--muted)">${esc(a)}</p></div>`).join('')}</div></div>`;
}

/* ───────── خوش‌آمد و آموزش ───────── */
function viewSplash() {
  return `<div class="full splash"><div><div class="orb live"><i></i><i></i><i></i><div class="core">${ic('tether')}</div></div><h1>${t('appName')}</h1><p>${t('tagline')}</p></div><small>${t('designedBy')}</small></div>`;
}
const OB = [['rocket', 'ob1'], ['share', 'ob2'], ['download', 'ob3'], ['wifi', 'ob4'], ['link', 'ob6'], ['doneall', 'ob5']];
function viewOnboarding() {
  const [icon, k] = OB[ui.tut], last = ui.tut === OB.length - 1;
  return `<div class="full"><div class="ob"><div class="stage"><div class="orb live"><i></i><i></i><i></i><div class="core">${ic(icon)}</div></div></div>
    <h1>${t(k + 'Title')}</h1><p>${t(k + 'Body')}</p>
    <div class="dots">${OB.map((_, i) => `<i class="${i === ui.tut ? 'on' : ''}"></i>`).join('')}</div>
    <div class="ob-nav"><button class="btn sm" data-act="obSkip" style="visibility:${last ? 'hidden' : 'visible'}">${t('obSkip')}</button>
    <div class="row" style="gap:10px">${ui.tut ? `<button class="btn" data-act="obPrev">${t('obPrev')}</button>` : ''}<button class="btn primary" data-act="${last ? 'obDone' : 'obNext'}">${last ? t('obDone') : t('obNext')}</button></div></div></div></div>`;
}

/* ───────── قاب برنامه ───────── */
function sidebar() {
  const h = S.host, f = S.flow, tab = tabOf(ui.route);
  const item = (to, icon, label) => `<button class="nav ${tab === to ? 'on' : ''}" data-act="go" data-to="${to}">${ic(icon)}<span>${label}</span></button>`;
  let pill = '';
  if (h.running) pill = `<div class="pill-state" data-act="go" data-to="host"><i class="dot"></i><span>${t('sharing')} · ${nf(h.clients)}</span></div>`;
  else if (f.s === 'done') pill = `<div class="pill-state" data-act="go" data-to="connect"><i class="dot"></i><span>${t('connected')}</span></div>`;
  return `<div class="brand"><div class="logo">${ic('tether')}</div><div><b>${t('appName')}</b><small>Desktop</small></div></div>
    ${item('home', 'home', t('navHome'))}${item('menu', 'grid', t('navMenu'))}${item('help', 'info', t('navHelp'))}
    <div class="grow"></div>${pill}<div class="side-foot">${t('designedBy')}</div>`;
}

function mainView() {
  const r = ui.route;
  switch (r) {
    case 'home': return viewHome(); case 'host': return viewHost(); case 'receive': return viewReceive();
    case 'connect': return viewConnect(); case 'scan': return viewScan();
    case 'menu': return viewMenu(); case 'm-setup': return viewSetup(); case 'm-share': return viewShareSettings();
    case 'm-recv': return viewRecvSettings(); case 'm-look': return viewLook(); case 'm-general': return viewGeneral();
    case 'm-privacy': return viewPrivacy(); case 'm-about': return viewAbout();
    case 'help': return viewHelp(); default: return r.startsWith('h-') ? viewHelpPage(r) : viewHome();
  }
}

function render(force) {
  if (!S) return;
  if (ui.route === 'splash' || ui.route === 'onboarding') {
    const html = ui.route === 'splash' ? viewSplash() : viewOnboarding();
    const el = document.getElementById('app');
    if (lastMain !== html || force) { el.innerHTML = html; lastMain = html; lastSide = ''; }
    return;
  }
  const app = document.getElementById('app');
  if (!document.getElementById('main')) { app.innerHTML = '<nav class="side" id="side"></nav><main class="main" id="main"></main>'; lastSide = lastMain = ''; }
  const side = document.getElementById('side'), main = document.getElementById('main');
  const sh = sidebar();
  if (sh !== lastSide) { side.innerHTML = sh; lastSide = sh; }
  const a = document.activeElement;
  if (!force && a && main.contains(a) && /^(INPUT|SELECT|TEXTAREA)$/.test(a.tagName)) return;
  if (!force && ui.route === 'scan') return;
  const mh = mainView();
  if (mh !== lastMain || force) {
    main.classList.toggle('noanim', !ui.enter);
    const st = main.scrollTop;
    main.innerHTML = mh; lastMain = mh;
    main.scrollTop = ui.enter ? 0 : st;
    ui.enter = false;
    ensureCam();
  }
}

/* ───────── ناوبری ───────── */
function go(route) { stopCamIfLeaving(route); ui.route = route; ui.enter = true; render(true); }
function back() { go(parentOf(ui.route)); }

/* ───────── پنجره‌های گفتگو ───────── */
function modalHtml(m) {
  if (m.type === 'code') return `<h3>${t('codeTitle')}</h3><p class="sub">${t('codeSub')}</p><div id="digits-box"></div>
    <div class="keypad">${[1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => `<button data-act="digit" data-d="${n}">${n}</button>`).join('')}<button data-act="paste">${ic('paste')}</button><button data-act="digit" data-d="0">0</button><button data-act="del">${ic('backspace')}</button></div>
    <details style="margin-top:14px"><summary style="cursor:pointer;color:var(--muted)">${t('hostAddr')}</summary><label class="field"><input type="text" id="addr" placeholder="192.168.1.20" value="${esc(ui.addr)}"><small class="sub" style="margin-top:6px">${t('hostAddrHint')}</small></label></details>
    <div class="actions"><button class="btn" data-act="closeModal">${t('cancel')}</button><button class="btn primary" id="code-go" data-act="submitCode">${ic('check')}${t('connectBtn')}</button></div>`;
  if (m.type === 'link') return `<h3>${t('linkTitle')}</h3><p class="sub">${t('linkSub')}</p><textarea id="linktxt" rows="3" placeholder="hotshare://connect?code=…"></textarea>
    <div class="actions"><button class="btn" data-act="closeModal">${t('cancel')}</button><button class="btn primary" data-act="submitLink">${ic('check')}${t('connectBtn')}</button></div>`;
  if (m.type === 'hotspot') return `<h3>${t('hotspotDetails')}</h3><p class="sub">${t('hostHotspotHint')}</p>
    <label class="field"><span>${t('hostHotspotName')}</span><input type="text" id="ap-ssid" class="rtl-ok" value="${esc(S.prefs.apSsid)}"></label>
    <label class="field"><span>${t('wgPassword')}</span><input type="password" id="ap-psk" value="${esc(S.prefs.apPsk)}"></label>
    <p class="sub" style="margin-top:8px">${t('platformNote')}</p>
    <div class="actions"><button class="btn" data-act="closeModal">${t('cancel')}</button><button class="btn primary" data-act="saveHotspot">${t('save')}</button></div>`;
  if (m.type === 'cable') return `<h3>${t('cableTitle')}</h3>${[1, 2, 3, 4].map((n) => `<h4 style="margin:14px 0 4px">${t('cabH' + n)}</h4><p class="sub" style="margin:0">${t('cabB' + n)}</p>`).join('')}<p class="sub" style="margin-top:14px">${t('cabNote')}</p>
    <div class="actions"><button class="btn" data-act="openGuides">${t('guidesAll')}</button><button class="btn primary" data-act="closeModal">${t('close')}</button></div>`;
  if (m.type === 'approve') return `<div class="stage" style="padding-top:0"><div class="orb live" style="transform:scale(.7);margin:-20px 0"><i></i><i></i><i></i><div class="core">${ic('people')}</div></div></div><h3 style="text-align:center">${t('approveTitle')}</h3>
    <p class="big-sub"><b>${esc(m.req.name)}</b> ${t('approveBody')}</p>
    <div class="stack" style="margin-top:20px"><button class="btn primary block" data-act="approve" data-c="ALWAYS">${t('allowAlways')}</button><button class="btn block" data-act="approve" data-c="ONCE">${t('allowOnce')}</button><button class="btn danger block" data-act="approve" data-c="DENY">${t('deny')}</button></div>`;
  return '';
}
function renderModal() {
  const root = document.getElementById('modal-root');
  if (!ui.modal) { root.innerHTML = ''; lastModalKey = ''; return; }
  const key = ui.modal.type + (ui.modal.req ? ui.modal.req.name : '');
  if (key === lastModalKey) return;
  lastModalKey = key;
  root.innerHTML = `<div class="scrim" data-act="scrim"><div class="modal" role="dialog">${modalHtml(ui.modal)}</div></div>`;
  if (ui.modal.type === 'code') updateDigits();
  const f = root.querySelector('textarea, #ap-ssid'); if (f) f.focus();
}
function openModal(m) { ui.modal = m; if (m.type === 'code') ui.code = ''; renderModal(); }
function closeModal() { const was = ui.modal; ui.modal = null; renderModal(); if (was && was.type === 'approve') API.call('answer', 'DENY'); }
function updateDigits() {
  const box = document.getElementById('digits-box'); if (!box) return;
  box.innerHTML = `<div class="digits">${Array.from({ length: 8 }, (_, i) => `<span class="${i === 3 ? 'gap' : ''} ${i === ui.code.length ? 'cur' : ''}">${ui.code[i] || ''}</span>`).join('')}</div>`;
  const go = document.getElementById('code-go'); if (go) go.disabled = ui.code.length !== 8;
}
function addDigits(s) {
  const d = String(s).replace(/[۰-۹]/g, (c) => String(c.charCodeAt(0) - 0x06f0)).replace(/[٠-٩]/g, (c) => String(c.charCodeAt(0) - 0x0660)).replace(/\D/g, '');
  ui.code = (ui.code + d).slice(0, 8); updateDigits();
}

/* ───────── پیام کوتاه ───────── */
function toast(msg) {
  const root = document.getElementById('toast-root'), el = document.createElement('div');
  el.className = 'toast'; el.textContent = msg; root.appendChild(el);
  setTimeout(() => el.remove(), 2600);
}

/* ───────── دوربین / QR ───────── */
const cam = { stream: null, timer: null, last: 0, det: null };
async function ensureCam() {
  const v = document.getElementById('cam');
  if (ui.route !== 'scan' || !v || cam.stream) return;
  const canDecode = !!(window.jsQR || 'BarcodeDetector' in window);
  if (!canDecode) return;
  try {
    cam.stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: { ideal: 1280 } } });
    v.srcObject = cam.stream; ui.camErr = null;
    if (!window.jsQR && 'BarcodeDetector' in window) cam.det = new BarcodeDetector({ formats: ['qr_code'] });
    const c = document.createElement('canvas'), x = c.getContext('2d', { willReadFrequently: true });
    cam.timer = setInterval(async () => {
      if (!v.videoWidth) return;
      const w = 640, h = Math.round(640 * v.videoHeight / v.videoWidth); c.width = w; c.height = h; x.drawImage(v, 0, 0, w, h);
      const txt = await decodeCanvas(c, x); if (txt) scanned(txt);
    }, 180);
  } catch { ui.camErr = true; lastMain = ''; render(true); }
}
async function decodeCanvas(c, x) {
  try {
    if (window.jsQR) { const d = x.getImageData(0, 0, c.width, c.height); const r = window.jsQR(d.data, d.width, d.height, { inversionAttempts: 'attemptBoth' }); return r ? r.data : null; }
    if (cam.det || 'BarcodeDetector' in window) { const det = cam.det || new BarcodeDetector({ formats: ['qr_code'] }); const r = await det.detect(c); return r[0] ? r[0].rawValue : null; }
  } catch {} return null;
}
function stopCam() { if (cam.timer) clearInterval(cam.timer); cam.timer = null; if (cam.stream) cam.stream.getTracks().forEach((tr) => tr.stop()); cam.stream = null; }
function stopCamIfLeaving(next) { if (next !== 'scan') stopCam(); }
async function scanned(text) {
  if (Date.now() - cam.last < 2500) return; cam.last = Date.now();
  const r = await API.call('connectUri', text);
  if (r && r.ok) { stopCam(); go('connect'); } else if (r && r.error === 'SHARING') toast(t('ownVpnBusy')); else toast(t('scanInvalid'));
}
function scanFile(file) {
  const img = new Image();
  img.onload = async () => {
    const c = document.createElement('canvas'); c.width = img.naturalWidth; c.height = img.naturalHeight;
    const x = c.getContext('2d', { willReadFrequently: true }); x.drawImage(img, 0, 0);
    const txt = await decodeCanvas(c, x); if (txt) scanned(txt); else toast(t('scanInvalid'));
  };
  img.src = URL.createObjectURL(file);
}

/* ───────── عملیات ───────── */
function parseProxy(s) {
  const m = {}; String(s).split(';').forEach((p) => { const i = p.indexOf('='); if (i > 0) m[p.slice(0, i)] = p.slice(i + 1); else m.plain = p; });
  const pick = (v, type) => { const [host, port] = v.replace(/^\w+:\/\//, '').split(':'); return { enabled: true, type, host, port: Number(port) }; };
  return m.socks ? pick(m.socks, 'socks5') : m.http ? pick(m.http, 'http') : pick(m.plain || s, 'http');
}
async function setPrefs(patch) {
  for (const [k, v] of Object.entries(patch)) { if (k === 'upstream') Object.assign(S.prefs.upstream, v); else S.prefs[k] = v; }
  applyLook(); await API.call('setPrefs', patch); lastMain = ''; render(true);
}
const A = {
  go: (el) => go(el.dataset.to), back: () => back(), scrim: (el, ev) => { if (ev.target === el) closeModal(); },
  hostTab: (el) => { ui.hostTab = el.dataset.tab; render(true); },
  hostToggle: async () => {
    if (S.host.running) { await API.call('hostStop'); return; }
    const r = await API.call('hostStart');
    if (r && r.error) toast(r.error === 'OWN_VPN_BUSY' ? t('ownVpnBusy') : r.error === 'PORT_BUSY' ? t('hostPortBusy') : r.error);
    else ui.hostTab = 'connect', render(true);
  },
  copy: async (el) => { try { await navigator.clipboard.writeText(el.dataset.text); toast(t('copied')); } catch {} },
  newCode: async () => { await API.call('hostNewCode'); toast(t('codeRegenerated')); },
  toggle: (el) => setPrefs({ [el.dataset.key]: !S.prefs[el.dataset.key] }),
  pref: (el) => setPrefs({ [el.dataset.key]: el.dataset.val }),
  upToggle: () => setPrefs({ upstream: { enabled: !S.prefs.upstream.enabled } }),
  useDetected: () => setPrefs({ upstream: parseProxy(S.env.detectedProxy) }),
  enableProxy: () => setPrefs({ setSystemProxy: true }),
  clearTrusted: async () => { await API.call('clearTrusted'); toast(t('trustedCleared')); },
  openWifi: () => API.call('openWifi'), openHotspot: () => API.call('openHotspot'), openVpn: () => API.call('openVpn'),
  firewall: async () => { const r = await API.call('firewall'); toast(r && r.ok ? t('firewallDone') : t('firewallFail')); },
  codeModal: () => openModal({ type: 'code' }), linkModal: () => openModal({ type: 'link' }), cableModal: () => openModal({ type: 'cable' }), openGuides: () => { ui.modal = null; renderModal(); go('help'); }, hotspotModal: () => openModal({ type: 'hotspot' }),
  closeModal: () => closeModal(),
  digit: (el) => addDigits(el.dataset.d), del: () => { ui.code = ui.code.slice(0, -1); updateDigits(); },
  paste: async () => { try { addDigits(await navigator.clipboard.readText()); } catch {} },
  submitCode: async () => {
    if (ui.code.length !== 8) return;
    const a = document.getElementById('addr'); ui.addr = a ? a.value.trim() : '';
    const r = await API.call('connectCode', { code: ui.code, ip: ui.addr || null });
    if (r && r.ok) { ui.modal = null; renderModal(); go('connect'); } else toast(r && r.error === 'SHARING' ? t('ownVpnBusy') : t('invalidLink'));
  },
  submitLink: async () => {
    const r = await API.call('connectUri', document.getElementById('linktxt').value);
    if (r && r.ok) { ui.modal = null; renderModal(); go('connect'); } else toast(r && r.error === 'SHARING' ? t('ownVpnBusy') : t('invalidLink'));
  },
  saveHotspot: async () => { const s = document.getElementById('ap-ssid').value.trim(), p = document.getElementById('ap-psk').value; ui.modal = null; renderModal(); await setPrefs({ apSsid: s, apPsk: p }); },
  approve: async (el) => { ui.modal = null; renderModal(); await API.call('answer', el.dataset.c); },
  showPw: () => { ui.showPw = !ui.showPw; render(true); },
  cancelConn: async () => { await API.call('cancel'); go('receive'); },
  disconnect: async () => { await API.call('disconnect'); go('home'); },
  retryLast: () => API.call('retryLast'), retryJoin: () => API.call('retryJoin'),
  failBack: async () => { await API.call('resetFlow'); go('receive'); },
  scanFile: () => document.getElementById('qrfile').click(),
  tutorial: () => { ui.tut = 0; ui.route = 'onboarding'; render(true); },
  obNext: () => { ui.tut++; render(true); }, obPrev: () => { ui.tut--; render(true); },
  obSkip: () => finishTutorial(), obDone: () => finishTutorial()
};
function finishTutorial() { setPrefs({ tutorialSeen: true }); go('home'); }

document.addEventListener('click', (e) => { const el = e.target.closest('[data-act]'); if (el && A[el.dataset.act]) { e.preventDefault(); A[el.dataset.act](el, e); } });
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && ui.modal) return closeModal();
  if (ui.modal && ui.modal.type === 'code' && !/^(INPUT|TEXTAREA)$/.test(document.activeElement.tagName)) {
    if (/^[0-9۰-۹٠-٩]$/.test(e.key)) addDigits(e.key); else if (e.key === 'Backspace') A.del(); else if (e.key === 'Enter') A.submitCode();
  } else if ((e.key === 'Enter' || e.key === ' ') && e.target.matches && e.target.matches('[role=button][data-act]')) { e.preventDefault(); e.target.click(); }
});
document.addEventListener('paste', (e) => { if (ui.modal && ui.modal.type === 'code' && !/^(INPUT|TEXTAREA)$/.test(document.activeElement.tagName)) addDigits((e.clipboardData || window.clipboardData).getData('text')); });
document.addEventListener('change', (e) => {
  const el = e.target;
  if (el.id === 'qrfile' && el.files[0]) { scanFile(el.files[0]); el.value = ''; return; }
  if (el.dataset.pref) setPrefs({ [el.dataset.pref]: el.type === 'number' ? Number(el.value) : el.value });
  else if (el.dataset.up) setPrefs({ upstream: { [el.dataset.up]: el.dataset.up === 'port' ? Number(el.value) : el.value } });
});

/* ───────── ظاهر و زبان ───────── */
function applyLook() {
  if (!S) return;
  const root = document.documentElement, th = S.prefs.theme;
  root.dataset.theme = th === 'system' ? (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark') : th;
  root.lang = lang(); root.dir = isFa() ? 'rtl' : 'ltr';
  document.title = 'HotShare';
}
matchMedia('(prefers-color-scheme: light)').addEventListener('change', () => { applyLook(); });

/* ───────── دریافت وضعیت ───────── */
function onState(s) {
  const prev = S; S = s; applyLook();
  if (ui.route === 'splash') return;
  if (prev) {
    if (prev.flow.s === 'idle' && s.flow.s === 'working' && ui.route !== 'connect') { ui.route = 'connect'; ui.enter = true; lastMain = ''; }
    if (prev.flow.s !== 'failed' && s.flow.s === 'failed' && ui.route !== 'connect') { ui.route = 'connect'; ui.enter = true; lastMain = ''; }
    if (prev.flow.s !== 'needwifi' && s.flow.s === 'needwifi' && ui.route !== 'connect') { ui.route = 'connect'; ui.enter = true; lastMain = ''; }
  }
  const pend = s.host.pending;
  if (pend && !(ui.modal && ui.modal.type === 'approve')) openModal({ type: 'approve', req: pend });
  if (!pend && ui.modal && ui.modal.type === 'approve') { ui.modal = null; renderModal(); }
  render();
}

async function init() {
  S = await API.call('getState');
  applyLook(); render(true);
  try { const d = await navigator.mediaDevices.enumerateDevices(); ui.camOk = d.some((x) => x.kind === 'videoinput'); } catch { ui.camOk = false; }
  API.onState(onState);
  API.onEvent((ev) => { if (ev.type === 'joined') toast(L(`${ev.name} وصل شد`, `${ev.name} connected`)); });
  setTimeout(() => { ui.route = S.prefs.tutorialSeen && !S.prefs.tutorialAtStart ? 'home' : 'onboarding'; ui.tut = 0; ui.enter = true; render(true); }, window.__HS_FAST ? 50 : 1700);
}
window.__hsDebug = { go: (r) => go(r), ui, render: () => render(true), setTab: (t2) => { ui.hostTab = t2; render(true); }, openModal };
init();
})();
