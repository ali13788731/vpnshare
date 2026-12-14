# Test report (what was really run)

Environment: Linux x86-64 sandbox, Go 1.27, Kotlin 2.1.20 / JDK 21, Node 22. **No Android SDK/NDK, no Gradle/Maven access, no Windows, no phone.**

## Automated, executed — all passed
| Suite | Result | What it proves |
|---|---|---|
| `tools/jvmtest` — Kotlin host engine on a JVM (`docs/test-output-jvm.txt`) | **25/25 PASS** | auth, TCP relay, accounting, wrong-code lock, kick, block/unblock, **speed limit enforced (2.7 s for 60 KB at 20 KB/s)**, data quota, loopback/private destinations refused, approval deny/allow (asked once per device), **UDP ASSOCIATE**, connection cap, device cap, discovery responder, user-name codec |
| `windows` Go tests against the **real Kotlin host engine** (`docs/test-output-windows-go.txt`) | **7/7 PASS** | probe OK / wrong code / unreachable; HTTP proxy; HTTPS CONNECT; SOCKS5 with a **domain name** (resolved by the host); **UDP** echo through the relay; byte accounting; local port is not a web server; full connect lifecycle with proxy set + restored; wrong-code failure leaves nothing behind; **crash recovery** and "never overwrite a foreign proxy"; **auto-reconnect after the host is killed and restarted**; owner-denied device gets HTTP 403; **UDP broadcast discovery end-to-end** |
| Desktop UI (4.0), two instances in Chromium: share, receive by code, approve, disconnect, stop, FA/EN, narrow window | PASS | the old jsdom script was removed with the old page |
| Windows host ↔ Windows client (`host_test.go`, run on Linux) | PASS | not yet tried on real Windows hardware |
| Close dialog / minimize / exit, locks between share and receive (Chromium, 2 instances) | PASS | tray icon code is only cross-compiled: not run on Windows, Wine is broken in the sandbox |
| Android 4.0 UI | NOT BUILT | to be verified by the CI build and on a phone |
| `go vet` for linux and windows, `gofmt` | PASS | |
| PE inspection of the two `.exe` | PASS | x86-64 GUI, icon + manifest present, installer payload byte-identical to `HotShare.exe` |

## NOT tested — needs real hardware (do not trust yet)
* **Android app**: new/changed Kotlin (HostService, ClientTunnelService, Prefs/Secret, screens, manifest, resources) was only syntax-parsed; it has **never been compiled or run**. Expect to fix small compile errors on the first Gradle build. The host *engine* itself (`Socks5Server.kt`, `Wire.kt`, `DiscoveryResponder.kt`) is compiled and tested.
* **Windows installer/uninstaller, registry writes, DPAPI, WinINET notification, Edge app-window launch, webcam QR**: compiled for Windows but never executed on Windows (proxy logic is tested through a stand-in; the registry code is not).
* **USB tethering path**, **hotspot isolation behaviour**, multiple phone brands/Android versions, battery/RAM/heat over long runs, screen-off behaviour, Wi-Fi on/off cycles on real devices, 2+ receivers in parallel on phones.
* Windows 7/8 are unsupported (Go ≥ 1.21 needs Windows 10+).

## Sizes
| Item | Before | After |
|---|---|---|
| Windows installer | Electron 33 NSIS installer — **not measured here**; Electron apps are typically ~70–100 MB | **5.3 MB** (`HotShare-Setup.exe` 5,558,272 B); installed `HotShare.exe` 7.8 MB |
| Android APK | not measurable here (cannot build) — expect **+≈5.5 MB** for the embedded installer, partly offset by `resourceConfigurations` | not measured |
