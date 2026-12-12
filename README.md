# HotShare

اشتراک اینترنت **secure connection گوشی اندروید** با گوشی دیگر یا کامپیوتر **ویندوز**.
Share secure internet internet between phones and Windows PCs, in every direction.

* **ویندوز ۴٫۰ هم می‌تواند اشتراک بگذارد** (کامپیوتر ← گوشی و کامپیوتر ← کامپیوتر).
* **میزبان (Android)**: secure connection را روشن می‌کنی، «اشتراک secure connection» را می‌زنی، QR/کد ۸ رقمی نمایش داده می‌شود.
* **دریافت‌کننده**: گوشی (رادار بلوتوث / QR / کد / IP) یا **نسخه‌ی سبک ویندوز** (QR با وب‌کم، کد و IP، لینک).
* داشبورد زنده: هر دستگاه با سرعت، حجم، تأخیر؛ قطع، مسدود، سقف سرعت، سقف حجم، اولویت؛ تأیید دستگاه‌های تازه.
* نسخه‌ی ویندوز بدون Administrator نصب می‌شود (دیوار آتش ویندوز ممکن است هنگام اولین اشتراک اجازه بخواهد). فایل نصب داخل APK است: منو ← «نسخه ویندوز».

## Layout
| Path | What |
|---|---|
| `app/` | Android app (Kotlin, Compose) |
| `windows/` | Windows client + installer (Go, standard library only) |
| `brand/` | Logo set: colour, mono, app icon (SVG, PNG, ICO) |
| `tools/` | build script for Windows, JVM / UI tests |
| `docs/` | audit, architecture, test report, old 3.0 user guides (the current guide is inside the app) |

## Build
```
tools/build-windows.sh        # Go >= 1.22  -> dist/HotShare.exe, dist/HotShare-Setup.exe (+ copy into app assets)
./setup_native.sh && gradle assembleRelease    # Android (needs the Android SDK/NDK; see CI)
```
Read **docs/AUDIT.md** (what was found/fixed/still open), **docs/TEST_REPORT.md** (what was really tested).

> Honest status: the Windows client and the host engine are tested here; the Android app changes could **not** be compiled in the environment used to prepare this version (no Android SDK / Maven access) and the Windows installer was not run on a real Windows machine. See the test report.

## اشتراک و کافه‌بازار (Subscription / Bazaar)
* در پنل پیشخوان بازار دو محصول اشتراکی با شناسه‌های `sub_monthly` و `sub_yearly` بسازید؛ قیمت‌ها را همان‌جا تعیین کنید.
* کلید RSA برنامه را (پیشخوان ← پرداخت درون‌برنامه‌ای) در GitHub Secrets با نام `BAZAAR_RSA` بگذارید.
* اندروید: ۳۰۰ مگابایت تست رایگان (حجم اشتراک‌گذاری + دریافت). بار اول بدون اینترنت و کافه‌بازار برنامه باز نمی‌شود؛ هر ۱۵ ثانیه از بازار پرسیده می‌شود؛ بعد از تمام شدن تست و بدون اشتراک همه‌چیز قفل است.
* ویندوز فعلاً رایگان است؛ اگر گوشی میزبان اشتراک داشته باشد، برنامه‌ی ویندوز فقط «اشتراک خریداری شده» را نشان می‌دهد.
* خروجی‌های GitHub Actions: `HotShare-Windows` (Setup + Portable)، `HotShare-Android` (APK)، `HotShare-All` (هر دو).
