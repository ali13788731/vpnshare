# HotShare — technical overview

```
 host phone (Android)                                   receiver
 ┌──────────────────────────────┐   SOCKS5 (user/pass)   ┌─────────────────────────────┐
 │ HostService (foreground)     │◄──────────────────────►│ Android: ClientTunnelService   │
 │  └ Socks5Server  (TCP+UDP)   │   TCP 20000-39999      │   hev-socks5-tunnel (tun)   │
 │  └ DiscoveryResponder UDP    │◄── "HS1?" broadcast ───│ Windows: HotShare.exe       │
 │  └ BLE host / LOHS hotspot   │        47474           │   local proxy 127.0.0.1     │
 └──────────────────────────────┘                        └─────────────────────────────┘
```

* **Wire contract** (`core/Wire.kt`, `windows/pairing.go`): SOCKS5 user `hs:<base64url(name)>[:<deviceId>]`, password = 8-digit code, port = `20000 + (first 4 digits) % 20000`. Link/QR: `hotshare://connect?ip=&code=&ssid=&n=`.
* **Host engine** (`host/Socks5Server.kt`): bounded threads; escalating per-IP lock-out; per-device accounting and rules (`DeviceRule`: speed cap, data quota, priority, block); optional approval hook; destination policy; token-bucket shaping per device and in total; event ring buffer (no secrets).
* **Discovery** (`host/DiscoveryResponder.kt`, `windows/discovery.go`): query `HS1?`, answer `HS1!<port>|<name>`; carries no secret.
* **Android receiver**: `VpnService` + `hev-socks5-tunnel` (mapdns → DNS is resolved by the host inside its secure connection, IPv4+IPv6 routes, UDP). Foreground notification, retry loop with back-off.
* **Windows client** (`windows/`, Go standard library only):
  * `upstream.go` SOCKS5 client · `bridge.go` local SOCKS5+HTTP/HTTPS proxy on 127.0.0.1 only (loopback, bounded connections, idle time-outs, SOCKS5 UDP ASSOCIATE)
  * `connector.go` find → verify → tunnel → watchdog (3 s) → reconnect with back-off; internet/speed test through the phone
  * `proxy.go` + `platform_windows.go` WinINET proxy set/restore with on-disk backup, crash recovery; DPAPI for the saved code
  * `server.go` + `ui/` the interface: a local web page (127.0.0.1, per-run secret, Host-header check, CSP) shown in an Edge/Chrome *app window*; closing the window = disconnect + restore + exit
  * `installer/` per-user installer (no admin); uninstall = `HotShare.exe --uninstall` (restores proxy, removes files, shortcut, registry entry, data)

## Build
* Windows: `tools/build-windows.sh` (needs Go ≥ 1.22 only) → `dist/HotShare.exe`, `dist/HotShare-Setup.exe` and a copy in `app/src/main/assets/` (shipped inside the APK).
* Android: Gradle as before (`gradle assembleDebug`); CI does the Windows step first.
* Tests: `tools/jvmtest/run.sh` (host engine on a JVM), `cd windows && HS_HOST_JAR=<jar> go test ./...` (Windows core against the *real* Kotlin host engine). `windows/host.go` is the Windows host (same wire contract as the Android one), tested in `host_test.go`.

## Links (4.1)
Receiver order: same network (`lan=`/`ip=` probed) -> Bluetooth (`psm=` + the LE address it was found at; `ble/BtLink.kt`:
hello `HSB1|id|code|name`, then frames `[ch u16][op u8][len u16][payload]`; host side connects every channel to its own
local SOCKS5 server, receiver side runs a 127.0.0.1 bridge that hev-socks5-tunnel uses, UDP-over-TCP mode) -> hotspot
(ssid/psk, joined automatically) -> USB tether. SOCKS5 user may end in `:L` (keep-alive of a live tunnel).
