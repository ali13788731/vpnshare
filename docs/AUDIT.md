# Source audit — problems found and what was done

Status legend: **FIXED** = changed in source and verified by an automated test on this machine ·
**FIXED (not built)** = changed in the Android source but the APK could not be built here, so it is *not compiled or run* ·
**OPEN** = still a limitation.

| # | Problem found in the original source | Status |
|---|---|---|
| 1 | SOCKS5 host used an **unbounded** thread pool; any number of half-open connections could exhaust phone resources | FIXED (JVM tests) — bounded pool, pre-auth cap, per-device and total session caps, device cap |
| 2 | An authenticated receiver could reach **the phone itself, its loopback services and the host's LAN** (SSRF-style) | FIXED (JVM tests) — destination policy: loopback / link-local / own addresses always refused; private + CGNAT + ULA refused unless the owner allows |
| 3 | Wrong-code lock-out was a flat 5 tries/60 s per IP and the failure map grew without limit | FIXED (JVM tests) — escalating lock (60 s → 1 h), pruned map, failures counted and logged |
| 4 | No per-device accounting; devices were just IPs; no kick/block/limits/quota/priority | FIXED (JVM tests) — device identity = id in the SOCKS user name (fallback IP), live speed, bytes, latency, rules that survive reconnects |
| 5 | No per-device **approval** for devices that connected with a QR/code (only the Bluetooth path asked) | FIXED (JVM tests + Windows test) — first request of an unknown device is held until the owner decides; denied devices get SOCKS reply 2 and are blocked for 5 min |
| 6 | Hotspot/shared code, hotspot password and last link stored in plain `SharedPreferences` | FIXED (not built) — AES-256-GCM with a non-exportable Android Keystore key; old plain values are migrated on next save |
| 7 | Tunnel config file with the code (`tproxy.yml`) stayed in the cache directory | FIXED (not built) — deleted right after the engine starts |
| 8 | Host wake-lock was taken for 6 h in one go | FIXED (not built) — 30 min, renewed every 10 min by the service loop |
| 9 | Receiver `VpnService` was not a foreground service; no notification status/disconnect; a Wi-Fi blip ended the session | FIXED (not built) — foreground notification with Disconnect; automatic retry (2/4/8/16/30 s, max 6) for Wi-Fi-lost / host-stopped, real errors (wrong code, no permission) stop at once |
| 10 | Only one approval dialog at a time: a second device overwrote the first | FIXED (not built) — approvals are serialized |
| 11 | Discovery depended on scanning a /24 | FIXED — host now answers a secret-free UDP broadcast (`HS1?` → `HS1!port\|name`, port 47474, rate-limited); Windows tries address → gateway → broadcast → /24 scan only as last resort (broadcast tested end-to-end) |
| 12 | Windows app was Electron (cross-platform, heavy, host mode on PC) although only a light Windows receiver is wanted | FIXED — replaced by a pure-Go client (no third-party libraries); `desktop/` removed |
| 13 | Windows proxy settings could be left behind after a crash | FIXED (tests) — backup written *before* applying; crash recovery on next start; foreign proxies are never overwritten; restore on uninstall |
| 14 | "Connect to a computer" mode in the phone app pointed to a PC host that no longer exists (fake path) | FIXED (not built) — repurposed and re-worded as a real "code & IP" mode |
| 15 | Guide/tutorial incomplete and partly describing features that do not exist | FIXED (not built) — new 20-section searchable guide + FAQ (`HelpContent.kt`), also exported as `docs/USER_GUIDE.*.md` |
| 16 | No built-in diagnostics | FIXED (not built) — Troubleshooting screen (self-check with fixes) and a sanitized report (no codes/passwords/names/traffic); Windows has the same report |
| 17 | `portFor(code)` derives the port from the **first 4 digits** of the code, so a port scan reveals half the code | **OPEN** — kept for compatibility; mitigated by lock-out, approval of new devices and non-reusable codes (regenerate in settings) |
| 18 | The hop phone ⇄ receiver is **not encrypted** by HotShare (SOCKS5 user/password in clear) | **OPEN** — safe on a WPA hotspot, not on open Wi-Fi. A pinned-TLS layer would need a protocol change on both sides |
| 19 | Windows version uses the system proxy (no TUN driver): programs that ignore the proxy bypass the secure connection; UDP only for SOCKS5-UDP programs | **OPEN by design** (a TUN driver would make the app heavy and need admin rights); documented in the guide |
