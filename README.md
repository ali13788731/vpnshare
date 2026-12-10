# HotShare

اشتراک اینترنت **VPN گوشی اندروید** با گوشی دیگر یا کامپیوتر **ویندوز**.
Share the VPN internet of an Android phone with another phone or a Windows PC.

* **میزبان (Android)**: VPN را روشن می‌کنی، «اشتراک VPN» را می‌زنی، QR/کد ۸ رقمی نمایش داده می‌شود.
* **دریافت‌کننده**: گوشی (رادار بلوتوث / QR / کد / IP) یا **نسخه‌ی سبک ویندوز** (QR با وب‌کم، کد و IP، لینک).
* داشبورد زنده: هر دستگاه با سرعت، حجم، تأخیر؛ قطع، مسدود، سقف سرعت، سقف حجم، اولویت؛ تأیید دستگاه‌های تازه.
* نسخه‌ی ویندوز فقط **ابزار دریافت** است (حدود ۵٫۵ مگابایت نصب‌کننده، بدون Administrator). فایل نصب داخل APK است: منو ← «نسخه ویندوز».

## Layout
| Path | What |
|---|---|
| `app/` | Android app (Kotlin, Compose) |
| `windows/` | Windows client + installer (Go, standard library only) |
| `brand/` | Logo set: colour, mono, app icon (SVG, PNG, ICO) |
| `tools/` | build script for Windows, JVM / UI tests |
| `docs/` | audit, architecture, test report, user guides (FA/EN) |

## Build
```
tools/build-windows.sh        # Go >= 1.22  -> dist/HotShare.exe, dist/HotShare-Setup.exe (+ copy into app assets)
./setup_native.sh && gradle assembleRelease    # Android (needs the Android SDK/NDK; see CI)
```
Read **docs/AUDIT.md** (what was found/fixed/still open), **docs/TEST_REPORT.md** (what was really tested), **docs/USER_GUIDE.fa.md / .en.md**.

> Honest status: the Windows client and the host engine are tested here; the Android app changes could **not** be compiled in the environment used to prepare this version (no Android SDK / Maven access) and the Windows installer was not run on a real Windows machine. See the test report.
