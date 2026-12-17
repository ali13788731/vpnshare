# Changes

## 4.2.0 (not compiled on a device)
* Wizard progress bar fills each step fully, animated.
* Home, Help and Menu are swipeable pages with a page-fold effect.
* New round radar.
* Home shows the exact 300 MB quota with Bazaar status.
* Trial store: 4 copies, edited copy = trial used; Bazaar checked at splash.

## 4.1.0 (not compiled / not run on a device when written - see notes in the reply)

**Fixed**
* Last step "creating tunnel" failing: the tunnel config file was deleted right after the engine was started, but the
  engine reads it on its own thread (race). It is now deleted only after the engine is confirmed running; the failure page
  also says why (engine load / start / stopped / licence / permission).
* A phone was shown as "Galaxy ... connected" on the sharing phone while it was only checking: a device is now listed only
  once approved AND really asking for something or keeping its tunnel alive (`:L` marker in the SOCKS5 user name).
* Radar showed one device twice: the network answer `HS1!port|name|status` was parsed with the status inside the name, so
  it never matched the Bluetooth entry. Now parsed properly, ids added (Bluetooth advert + network answer), Bluetooth
  address changes handled, names no longer flip to a placeholder.
* Going back from "Usage monitor" (or any page) returned to the QR tab / top of the page: tab and guide state are now saved.
* QR code: bigger quiet zone, logo in the empty centre.

**New**
* Four ways to connect, tried best first: same Wi-Fi -> Bluetooth -> hotspot -> cable. Host screen lists them with status.
* Same Wi-Fi needs no hotspot (offer now carries the host's Wi-Fi address `lan=`); the app's own hotspot starts only if the
  host has no Wi-Fi and no Bluetooth link, or when the user taps "Make hotspot".
* Bluetooth data link (Android 10+): LE L2CAP channel, many SOCKS5 streams multiplexed (`ble/BtLink.kt`). Receiver keeps its own Wi-Fi.
* "What to share?" question when sharing starts: internet + secure connection, or secure connection only (refuses all
  traffic while the host's VPN is off).

## 4.0.0

* New flat design for Android and Windows (white cards, one blue, two big actions).
* Home names the four modes: phone/computer to phone/computer.
* Windows can now **share** (computer → phone, computer → computer): QR, code, device approval, secure connection adapter or local system proxy.
* Windows radar; camera and Bluetooth are detected and the UI adapts.
* Android radar also finds computers on the network; QR, code and devices are separate.
* After "Stop sharing": Bluetooth is switched off (Android 13+ asks), and hotspot / Wi-Fi / secure connection get one button each (apps cannot switch them off).
* One guide with steps and pictures; the old help pages and tutorial are gone.
* Persian interface contains no Latin words.
* Names are now «اشتراک اینترنت امن» / «دریافت اینترنت امن» on phone and computer.
* One device does either sharing or receiving: the other button, nav entry and screen are locked while one is on.
* Computer: pages redesigned (hero, separate QR / code / link panels, IP field, share page with running header); "Disconnect & exit" removed.
* Computer: closing the window asks "minimize or close completely?" when sharing/connected (minimize = tray icon next to the clock); a setting remembers the choice.
* Computer can save the phone app (HotShare.apk): embedded in the full build, or placed next to the program.
* Phone: Windows version in two flavours, installer and portable, each as a zip that also contains the phone's APK; plus "send the app to another phone".
* Phone settings: values sit in their own box with a drop-down arrow (max devices, speed cap, per-device speed/data).
* Phone: scroll position of every screen is kept when you come back.

## 3.0.0
**Windows**
- Electron app replaced by a tiny Go client (installer 5.5 MB; no third-party libraries; no Administrator rights; receiver only).
- Local proxy (SOCKS5 + HTTP/HTTPS, UDP associate) on 127.0.0.1 only; Windows proxy set automatically, backed up first, restored on disconnect / window close / next start after a crash / uninstall.
- Discovery: given address → gateways → UDP broadcast → /24 scan as last resort; QR (webcam), code, IP, link; "reconnect to last phone" (code stored with DPAPI).
- Status, latency/quality, live chart, internet + speed test through the phone, clear error causes with fixes, sanitized report, FA/EN, light/dark, animated logo, built-in guide with search and FAQ.
- Real installer / uninstaller (per-user, Start Menu, Apps & features entry, full clean-up).

**Android**
- Host engine rewritten: bounded threads, escalating lock-out, destination policy (no access to the phone itself / LAN by default), per-device accounting, kick/block, speed + data limits, priority, total cap, device cap, approval of new devices, UDP discovery responder, event log.
- Devices dashboard: live chart, per-device card with real controls; heat warning; quota warnings.
- Receiver: foreground notification with Disconnect; automatic reconnect with back-off; config with the code is deleted after start.
- Secrets (code, hotspot password, last link) encrypted with the Android Keystore.
- Windows installer packed in the APK; Menu → Windows version: save to storage or share (Bluetooth / Nearby / USB-transfer apps) + SHA-256.
- New 20-section searchable guide + FAQ, Troubleshooting screen with report, low-power mode, new logo/icons/splash animation.
- Removed the dead "connect to a PC host" path (re-worded as a real code & IP mode).
- Build: only fa/en resources, installer stored uncompressed, redundant META-INF files excluded.

---
# تغییرات نسخه‌ی موبایل (اتصال به موبایل / کامپیوتر)

## دو حالت مشخص برای «دریافت secure connection»
صفحه‌ی **دریافت secure connection** حالا بالای صفحه یک کلید دوحالته دارد:

| حالت | چه می‌کند |
|---|---|
| **موبایل** | همان رادار بلوتوث + اسکن QR + کد (بدون تغییر در رفتار). |
| **کامپیوتر** | راهنمای ۴ مرحله‌ای، اسکن QR، وارد کردن کد، **چسباندن لینک** `hotshare://`، آدرس دستی کامپیوتر (اختیاری) و دکمه‌ی **اتصال دوباره با یک لمس** به آخرین اتصال. |

در صفحه‌ی خانه هم زیر کارت «دریافت»، دو دکمه‌ی «از موبایل» و «از کامپیوتر» هست که مستقیم همان حالت را باز می‌کنند.

## امکانات جدید
- **پیدا کردن خودکار کامپیوتر** با فقط کد ۸ رقمی: برنامه اول دروازه‌ی وای‌فای را امتحان می‌کند (هات‌اسپات گوشی)، بعد کل زیرشبکه‌ی `/24` را برای پورتی که از کد ساخته می‌شود می‌گردد.
- **اشتراک روی وای‌فای معمولی**: قبلاً فقط وقتی هات‌اسپات روشن بود می‌شد secure connection داد. حالا اگر گوشی به یک وای‌فای وصل باشد، همان وای‌فای هم استفاده می‌شود (مثلاً کامپیوتر روی همان مودم). QR هم نام/رمز هات‌اسپات را در این حالت نمی‌گذارد.
- در تب «QR و کد» میزبان، کارت **«برای اتصال کامپیوتر»** با دکمه‌ی کپی لینک.
- **آخرین اتصال** ذخیره می‌شود و با یک لمس دوباره وصل می‌شود.

## دسته‌بندی ظاهر
- **منو** در سه بخش: «اتصال» (آماده‌سازی، تنظیمات اشتراک)، «برنامه» (زبان و ظاهر، عمومی)، «اطلاعات» (حریم خصوصی، درباره).
- **خانه** در دو بخش با عنوان: «اشتراک‌گذاری» و «دریافت».
- مرحله‌ی اول وضعیت میزبان از «هات‌اسپات» به **«شبکه»** تغییر کرد (چون هات‌اسپات یا وای‌فای هر دو قبول است).

## باگ‌هایی که پیدا و رفع شد
1. **اتصال با کد به کامپیوتر هیچ‌وقت کار نمی‌کرد**: آدرس میزبان فقط «دروازه‌ی وای‌فای» حدس زده می‌شد که روی مودم خانه خود مودم است. ← کشف خودکار زیرشبکه.
2. **درخواست مجوز و روشن کردن بلوتوث** به‌محض ورود به صفحه‌ی دریافت، حتی وقتی فقط QR/کد لازم بود. ← فقط در حالت «موبایل».
3. **شروع هم‌زمان دو اتصال** (مثلاً «تلاش دوباره» پشت‌سرهم): اتصال قبلی کامل متوقف نمی‌شد و دو پایپ‌لاین روی وای‌فای و تونل با هم کشمکش می‌کردند. ← اتصال جدید صبر می‌کند قبلی تمام شود.
4. **QR هات‌اسپات اشتباه برای وای‌فای معمولی**: اگر نام هات‌اسپات ذخیره شده بود ولی هات‌اسپات خاموش بود، همان در QR می‌رفت و گیرنده را به شبکه‌ی اشتباه می‌فرستاد.
5. **UDP روی میزبان**: پاسخ مقصدی که هم‌آی‌پی با کلاینت بود به‌اشتباه «بسته‌ی کلاینت» حساب می‌شد.
6. **سوکت‌های معلق**: وقتی کلاینت ناگهان از وای‌فای خارج می‌شد سوکت‌ها تا ابد باز می‌ماندند (keep-alive روشن نبود).
7. **کد با ارقام فارسی/عربی** در لینک و «Hotshare://» با حروف بزرگ پذیرفته نمی‌شد؛ و کوتاه کردن نام دستگاه به ۲۴ کاراکتر می‌توانست یک ایموجی را نصف کند.

## نکته
این تغییرات (Kotlin) را فقط با بررسی ساختاری (تعادل پرانتز، نام‌ها، importها) چک کرده‌ام؛ کامپایل واقعی با workflow «Build APK» روی GitHub انجام می‌شود.

# اتصال کامپیوتر↔کامپیوتر، کابل شبکه و کابل USB گوشی

## کامپیوتر (Desktop)
- **کشف خودکار فقط با کد ۸ رقمی** (`src/discovery.js`): میزبان یک پاسخ‌گوی UDP (پورت 47474) دارد؛ گیرنده روی همه‌ی کارت‌های شبکه broadcast می‌فرستد. روی LAN، وای‌فای و **کابل مستقیم** (آدرس‌های 169.254.x.x) کار می‌کند. اگر UDP جواب نداد، /24 هر کارت اسکن می‌شود (برای میزبان گوشی که UDP ندارد).
- کارت‌های **USB (گوشی)** و **کابل مستقیم** شناخته می‌شوند و در صفحه‌ی «اتصال» میزبان همه‌ی آدرس‌ها نمایش داده می‌شود.
- کارت «اتصال با کابل یا شبکه» با راهنمای ۴ حالت (فارسی/انگلیسی) در صفحه‌ی دریافت و صفحه‌ی اتصال میزبان.
- «باز کردن فایروال» ویندوز حالا پورت UDP کشف را هم باز می‌کند.
- تست‌های جدید: `test/discovery.test.js` (۱۴ تست، همه پاس).

## گوشی (Android) — کامپایل و روی گوشی تست نشده
- میزبان: اینترفیس `ncm0` (USB tethering جدیدتر) هم مثل `rndis0` شناخته می‌شود.
- دریافت: اگر گوشی به وای‌فای وصل نیست ولی USB tethering/هات‌اسپات روشن است، کامپیوتر روی همان لینک با اسکن /24 پیدا می‌شود. نگهبان secure connection هم این لینک را «قطع» حساب نمی‌کند.
