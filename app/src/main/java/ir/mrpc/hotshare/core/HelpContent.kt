package ir.mrpc.hotshare.core

/** The full in-app guide. Every statement describes something the app really does. */
class GuideSection(val title: String, val lines: List<String>, val numbered: Boolean = false)

object HelpContent {
    fun sections(fa: Boolean): List<GuideSection> = if (fa) listOf(
        GuideSection("معرفی برنامه", listOf(
            "HotShare اینترنت VPN یک گوشی اندروید را با گوشی یا کامپیوتر ویندوزی دیگر به اشتراک می‌گذارد. VPN را خودت روی گوشی میزبان روشن می‌کنی؛ HotShare فقط آن را به دستگاه دیگر می‌رساند.",
            "دو بخش دارد: «اشتراک VPN» (میزبان) و «دریافت VPN» (دریافت‌کننده)."
        )),
        GuideSection("میزبان و دریافت‌کننده", listOf(
            "میزبان: گوشی‌ای که VPN دارد و اینترنتش را می‌دهد.",
            "دریافت‌کننده: گوشی یا کامپیوتر ویندوزی که از اینترنت VPN میزبان استفاده می‌کند.",
            "یک گوشی هم‌زمان نمی‌تواند هم میزبان باشد هم دریافت‌کننده."
        )),
        GuideSection("فعال‌سازی VPN و شروع اشتراک (میزبان)", listOf(
            "VPN دلخواه را در گوشی روشن کن و مطمئن شو اینترنت دارد.",
            "HotShare ← «اشتراک VPN» ← «شروع اشتراک».",
            "هر مجوزی لازم بود برنامه توضیح می‌دهد و فقط همان لحظه می‌خواهد. اگر هات‌اسپات خودکار ساخته نشد، هات‌اسپات گوشی را دستی روشن کن.",
            "بعد از شروع، QR و کد ۸ رقمی نمایش داده می‌شود و یک اعلان دائمی با تعداد دستگاه‌ها و دکمه‌ی توقف دیده می‌شود."
        ), true),
        GuideSection("اتصال گوشی دوم", listOf(
            "روی گوشی دوم «دریافت VPN» را بزن.",
            "یکی از سه راه: رادار بلوتوث (نام میزبان را لمس کن)، اسکن QR، یا وارد کردن کد ۸ رقمی.",
            "اگر روی هات‌اسپات میزبان نیستی، برنامه نام وای‌فای را نشان می‌دهد و تنظیمات وای‌فای را باز می‌کند؛ بعد از اتصال به برنامه برگرد.",
            "پیام VPN اندروید را تأیید کن. با «متصل شدید» اینترنتت از VPN میزبان می‌گذرد."
        ), true),
        GuideSection("اتصال کامپیوتر ویندوز", listOf(
            "در همین برنامه: منو ← «نسخه ویندوز». فایل نصب HotShare-Setup.exe را ذخیره کن یا با بلوتوث/اشتراک نزدیک/USB به کامپیوتر بفرست. این گوشی خودش نمی‌تواند آن را نصب کند.",
            "روی کامپیوتر فایل را اجرا کن (نیازی به Administrator نیست) و HotShare را از Start Menu باز کن.",
            "در برنامه‌ی ویندوز QR میزبان را با وب‌کم بخوان، یا کد ۸ رقمی (و در صورت لزوم IP گوشی) را وارد کن و «اتصال» را بزن.",
            "با اتصال، پروکسی ویندوز خودکار روی برنامه تنظیم می‌شود و با قطع اتصال یا بستن پنجره به حالت قبل برمی‌گردد."
        ), true),
        GuideSection("اتصال با QR", listOf(
            "روی میزبان صفحه‌ی «اشتراک VPN» را باز نگه دار تا QR دیده شود.",
            "روی دریافت‌کننده (گوشی: دکمه‌ی اسکن؛ ویندوز: تب QR ← «باز کردن دوربین») QR را بخوان. اتصال خودکار شروع می‌شود."
        )),
        GuideSection("اتصال با کد و IP", listOf(
            "کد ۸ رقمی را از صفحه‌ی میزبان بخوان و وارد کن (ارقام فارسی هم پذیرفته می‌شود).",
            "در نسخه‌ی ویندوز IP اختیاری است؛ خالی بماند برنامه با آدرس gateway، پخش (broadcast) و در نهایت پویش شبکه میزبان را پیدا می‌کند. اگر پیدا نشد IP گوشی میزبان را بنویس.",
            "چهار رقم اول کد، پورت را تعیین می‌کند؛ اگر کد را اشتباه بنویسی ممکن است پیام «میزبان پیدا نشد» ببینی."
        )),
        GuideSection("اتصال USB", listOf(
            "گوشی میزبان را با کابل به کامپیوتر وصل کن.",
            "در گوشی: تنظیمات ← اتصال/شبکه ← هات‌اسپات و تترینگ ← «تترینگ USB» را روشن کن (نام گزینه بسته به برند فرق می‌کند).",
            "سپس در برنامه‌ی ویندوز کد را وارد کن؛ IP را خالی بگذار یا IP گوشی را بنویس.",
            "توجه: این روش روی گوشی واقعی باید توسط خودت آزمایش شود؛ هنوز روی دستگاه‌های مختلف تست نشده است."
        ), true),
        GuideSection("مجوزهای موردنیاز", listOf(
            "اعلان‌ها: برای نمایش وضعیت و دکمه‌ی توقف در اعلان دائمی (اندروید ۱۳ به بالا).",
            "بلوتوث و دستگاه‌های نزدیک: فقط برای رادار و تأیید دستگاه‌ها؛ بدون آن QR و کد کار می‌کنند.",
            "دوربین: فقط برای اسکن QR.",
            "موقعیت مکانی: اندروید برای ساخت هات‌اسپات و جستجوی بلوتوث در بعضی نسخه‌ها می‌خواهد؛ موقعیت شما ذخیره یا ارسال نمی‌شود.",
            "اگر مجوزی را رد کنی برنامه از کار نمی‌افتد؛ همان قابلیت غیرفعال می‌ماند و راه فعال‌سازی نشان داده می‌شود."
        )),
        GuideSection("مدیریت دستگاه‌های متصل", listOf(
            "در صفحه‌ی اشتراک، تب دستگاه‌ها هر دستگاه را با نام، IP، مدت اتصال، سرعت، حجم مصرف و تأخیر نشان می‌دهد.",
            "«قطع اتصال» اتصال همان لحظه را می‌بُرَد (دستگاه می‌تواند دوباره وصل شود). «مسدود کردن» آن را تا رفع مسدودی راه نمی‌دهد.",
            "دستگاه تازه قبل از استفاده از اینترنت باید تأیید شود (مگر در تنظیمات «تأیید خودکار» را روشن کرده باشی یا قبلاً «همیشه اجازه» داده باشی)."
        )),
        GuideSection("سرعت و حجم مصرفی", listOf(
            "بالای تب دستگاه‌ها مجموع ارسال/دریافت و نمودار زنده‌ی سرعت دیده می‌شود.",
            "هر دستگاه کارت جداگانه با سرعت لحظه‌ای و مجموع مصرف دارد."
        )),
        GuideSection("محدودیت سرعت و حجم", listOf(
            "روی کارت دستگاه «سرعت» را بزن تا سقف بین نامحدود، ۲۵۶ کیلوبایت، ۱ و ۳ مگابایت بر ثانیه بچرخد.",
            "«حجم» را بزن تا سقف بین نامحدود، ۵۰۰ مگابایت، ۱ و ۵ گیگابایت بچرخد. نزدیک سقف هشدار می‌آید و با رسیدن به آن اتصال قطع می‌شود.",
            "«اولویت بالا» دستگاه را از سقف سرعت کل مستثنا می‌کند. سقف سرعت کل و حداکثر تعداد دستگاه در منو ← تنظیمات اشتراک است."
        )),
        GuideSection("قطع و وصل اتصال", listOf(
            "میزبان: «توقف اشتراک» در برنامه یا در اعلان. همه‌ی اتصال‌ها بسته و منابع آزاد می‌شود.",
            "دریافت‌کننده: «قطع» در برنامه یا دکمه‌ی قطع در اعلان.",
            "اگر ارتباط موقتاً قطع شود (وای‌فای، تغییر IP)، دریافت‌کننده با فاصله‌های ۲، ۴، ۸، ۱۶ و ۳۰ ثانیه تا ۶ بار دوباره تلاش می‌کند و بعد دلیل را نشان می‌دهد."
        )),
        GuideSection("خطاهای رایج", listOf(
            "کد اشتباه: کد را دوباره از صفحه‌ی میزبان بخوان. بعد از چند تلاش اشتباه، آن دستگاه موقتاً قفل می‌شود.",
            "پیدا نشد: هر دو باید در یک شبکه باشند و اشتراک روشن باشد.",
            "وصل شدم ولی اینترنت ندارم: VPN میزبان باید وصل باشد و اینترنت داشته باشد؛ در ویندوز «آزمایش اینترنت» را بزن.",
            "«میزبان رد کرد»: میزبان باید دستگاه را تأیید کند یا سقف حجم/مسدودی برداشته شود."
        )),
        GuideSection("DNS، پروکسی، SOCKS5 و UDP", listOf(
            "ترافیک با SOCKS5 به گوشی میزبان می‌رسد و نام سایت‌ها را خود میزبان (داخل VPN) به IP تبدیل می‌کند؛ بنابراین DNS دریافت‌کننده‌ی اندروید بیرون از VPN نشت نمی‌کند.",
            "در ویندوز، برنامه‌هایی که پروکسی ویندوز را رعایت می‌کنند (مرورگرها) از VPN استفاده می‌کنند. برنامه‌هایی که آن را نادیده می‌گیرند باید SOCKS5 را دستی روی 127.0.0.1 و پورت برنامه بگذارند. نسخه‌ی ویندوز برای سبک ماندن درایور شبکه‌ی سراسری ندارد.",
            "UDP روی گوشی دریافت‌کننده پشتیبانی می‌شود؛ در ویندوز فقط برای برنامه‌هایی که خودشان SOCKS5 UDP بلدند.",
            "میزبان به‌طور پیش‌فرض اجازه نمی‌دهد دستگاه دریافت‌کننده به خود گوشی یا شبکه‌ی محلی (۱۰.x و ۱۹۲.۱۶۸.x) برسد؛ در منو ← تنظیمات اشتراک قابل تغییر است."
        )),
        GuideSection("مشکلات هات‌اسپات و وای‌فای", listOf(
            "بعضی هات‌اسپات‌ها ارتباط بین دستگاه‌ها را ایزوله می‌کنند؛ در تنظیمات هات‌اسپات «AP isolation» یا مشابه را خاموش کن.",
            "هات‌اسپات خودکار برنامه (Local-only) روی بعضی گوشی‌ها ساخته نمی‌شود؛ هات‌اسپات خود گوشی را روشن کن.",
            "اگر دریافت‌کننده وای‌فای دیگری را ترجیح می‌دهد، آن را فراموش کن یا دستی به هات‌اسپات میزبان وصل شو."
        )),
        GuideSection("بازیابی اتصال بعد از قطع", listOf(
            "برنامه خودش دوباره تلاش می‌کند (بخش «قطع و وصل»). اگر میزبان کد را عوض کرده باشد، پیام «کد اشتباه» می‌بینی؛ کد جدید را وارد کن.",
            "در ویندوز «اتصال به آخرین گوشی» از کد ذخیره‌شده (رمزنگاری‌شده با ویندوز) استفاده می‌کند."
        )),
        GuideSection("نصب و حذف نسخه‌ی ویندوز", listOf(
            "نصب: HotShare-Setup.exe را اجرا کن؛ برنامه در پوشه‌ی کاربر نصب می‌شود و میانبر Start Menu می‌سازد. اگر SmartScreen هشدار داد، چون فایل امضای دیجیتال پولی ندارد، «More info ← Run anyway».",
            "حذف: Settings ← Apps ← HotShare ← Uninstall. تنظیمات پروکسی بازگردانده و همه‌چیز پاک می‌شود."
        )),
        GuideSection("به‌روزرسانی برنامه", listOf(
            "اندروید: نسخه‌ی جدید APK را روی نسخه‌ی قبلی نصب کن؛ تنظیمات حفظ می‌شود.",
            "ویندوز: از منو ← نسخه ویندوز فایل نصب جدید را بگیر و روی نسخه‌ی قبلی اجرا کن."
        )),
        GuideSection("عیب‌یابی و گزارش فنی", listOf(
            "منو ← «عیب‌یابی» وضعیت VPN، باتری، مجوزها و اشتراک را می‌سنجد و برای هر مورد راه‌حل می‌دهد.",
            "دکمه‌ی «اشتراک گزارش» گزارش فنی را برای پشتیبانی می‌فرستد. کد، رمز، نام دستگاه‌ها و محتوای ترافیک در آن نیست."
        ))
    ) else listOf(
        GuideSection("About the app", listOf(
            "HotShare shares the VPN internet of an Android phone with another phone or a Windows computer. You turn the VPN on yourself on the host phone; HotShare only passes it on.",
            "Two parts: “Share VPN” (host) and “Get VPN” (receiver)."
        )),
        GuideSection("Host and receiver", listOf(
            "Host: the phone that has the VPN and gives its internet.",
            "Receiver: the phone or Windows computer that uses the host's VPN internet.",
            "A phone cannot be host and receiver at once."
        )),
        GuideSection("Turn on VPN and start sharing (host)", listOf(
            "Turn on your VPN on the phone and make sure it has internet.",
            "HotShare → “Share VPN” → “Start sharing”.",
            "If a permission is needed the app explains it and asks only then. If the automatic hotspot is not created, turn on the phone's hotspot yourself.",
            "After starting you see a QR and an 8-digit code, and a permanent notification with the device count and a stop button."
        ), true),
        GuideSection("Connect a second phone", listOf(
            "On the second phone tap “Get VPN”.",
            "Pick one of three ways: Bluetooth radar (tap the host's name), scan the QR, or type the 8-digit code.",
            "If you are not on the host's hotspot the app shows its Wi-Fi name and opens Wi-Fi settings; come back after joining.",
            "Accept Android's VPN prompt. At “Connected” your internet goes through the host's VPN."
        ), true),
        GuideSection("Connect a Windows computer", listOf(
            "In this app: Menu → “Windows version”. Save HotShare-Setup.exe or send it to the PC by Bluetooth / Nearby Share / USB. This phone cannot install it itself.",
            "On the PC run it (no Administrator needed) and open HotShare from the Start Menu.",
            "In the Windows app read the host's QR with the webcam, or type the 8-digit code (and the phone's IP if needed) and press Connect.",
            "While connected the Windows proxy is set automatically and goes back to normal when you disconnect or close the window."
        ), true),
        GuideSection("Connect with QR", listOf(
            "Keep the “Share VPN” page open on the host so the QR is visible.",
            "On the receiver (phone: scan button; Windows: QR tab → “Open camera”) read it. Connecting starts by itself."
        )),
        GuideSection("Connect with code and IP", listOf(
            "Read the 8-digit code on the host and type it (Persian digits are accepted too).",
            "In the Windows app the IP is optional; when empty it finds the host by gateway address, broadcast and finally a network scan. If that fails type the host phone's IP.",
            "The first four digits of the code select the port; a mistyped code can show “host not found”."
        )),
        GuideSection("Connect with USB", listOf(
            "Connect the host phone to the computer with a cable.",
            "On the phone: Settings → Network → Hotspot & tethering → turn on “USB tethering” (the name differs per brand).",
            "Then in the Windows app enter the code; leave IP empty or type the phone's IP.",
            "Note: please verify this on your own real phone; it has not been tested on many devices yet."
        ), true),
        GuideSection("Permissions explained", listOf(
            "Notifications: to show status and a stop button in the permanent notification (Android 13+).",
            "Bluetooth / nearby devices: only for the radar and approvals; QR and code work without it.",
            "Camera: only to scan a QR.",
            "Location: Android asks for it on some versions to create a hotspot or scan Bluetooth; your location is never stored or sent.",
            "If you refuse one the app keeps running; only that feature stays off and the way to enable it is shown."
        )),
        GuideSection("Managing connected devices", listOf(
            "On the sharing page the Devices tab lists each device with name, IP, time, speed, data used and latency.",
            "“Disconnect” cuts its connections now (it may reconnect). “Block” keeps it out until unblocked.",
            "A new device must be approved before it can use the internet (unless “auto approve” is on or you chose “always allow” before)."
        )),
        GuideSection("Speed and data usage", listOf(
            "At the top of the Devices tab you see total sent/received and a live speed chart.",
            "Every device has its own card with live speed and total usage."
        )),
        GuideSection("Limiting speed and data", listOf(
            "On a device card tap “Speed” to cycle: unlimited, 256 KB/s, 1 MB/s, 3 MB/s.",
            "Tap “Data” to cycle: unlimited, 500 MB, 1 GB, 5 GB. A warning appears near the limit and the device is cut when it is reached.",
            "“High priority” exempts a device from the total speed cap. The total cap and the maximum number of devices are in Menu → Sharing settings."
        )),
        GuideSection("Disconnect and reconnect", listOf(
            "Host: “Stop sharing” in the app or the notification. All connections close and resources are freed.",
            "Receiver: “Disconnect” in the app or the notification button.",
            "If the link drops briefly (Wi-Fi, IP change) the receiver retries after 2, 4, 8, 16 and 30 seconds, up to 6 times, then shows the reason."
        )),
        GuideSection("Common errors", listOf(
            "Wrong code: read the code again on the host. After several wrong tries that device is locked for a while.",
            "Not found: both must be on the same network and sharing must be on.",
            "Connected but no internet: the host's VPN must be connected and have internet; on Windows press “Test internet”.",
            "“Host refused”: the host must approve the device, or its data limit / block must be lifted."
        )),
        GuideSection("DNS, proxy, SOCKS5 and UDP", listOf(
            "Traffic reaches the host over SOCKS5 and the host resolves site names itself (inside its VPN), so the Android receiver's DNS does not leak outside the VPN.",
            "On Windows, programs that follow the Windows proxy (browsers) use the VPN. Programs that ignore it need SOCKS5 set manually to 127.0.0.1 and the app's port. The Windows version has no system-wide network driver, to stay light.",
            "UDP is supported on the receiving phone; on Windows only for programs that speak SOCKS5 UDP themselves.",
            "By default the host does not let a receiver reach the phone itself or local networks (10.x, 192.168.x); change it in Menu → Sharing settings."
        )),
        GuideSection("Hotspot and Wi-Fi problems", listOf(
            "Some hotspots isolate clients; turn off “AP isolation” or similar in the hotspot settings.",
            "The app's automatic (local-only) hotspot is not created on some phones; turn on the phone's own hotspot instead.",
            "If the receiver prefers another Wi-Fi, forget it or join the host's hotspot manually."
        )),
        GuideSection("Recovering after a drop", listOf(
            "The app retries by itself (see “Disconnect and reconnect”). If the host changed the code you see “wrong code”; enter the new one.",
            "On Windows “Reconnect to last phone” uses the saved code (encrypted by Windows)."
        )),
        GuideSection("Install and remove the Windows version", listOf(
            "Install: run HotShare-Setup.exe; it installs into your user folder and adds a Start Menu shortcut. If SmartScreen warns (no paid digital signature), choose “More info → Run anyway”.",
            "Remove: Settings → Apps → HotShare → Uninstall. Proxy settings are restored and everything is deleted."
        )),
        GuideSection("Updating the app", listOf(
            "Android: install the new APK over the old one; settings are kept.",
            "Windows: get the new installer from Menu → Windows version and run it over the old one."
        )),
        GuideSection("Troubleshooting and technical report", listOf(
            "Menu → “Troubleshooting” checks VPN, battery, permissions and sharing and gives a fix for each.",
            "“Share report” sends a technical report to support. It contains no codes, passwords, device names or traffic."
        ))
    )

    fun faq(fa: Boolean): List<Pair<String, String>> = if (fa) listOf(
        "آیا ترافیک رمزنگاری می‌شود؟" to "ارتباط بین دو دستگاه داخل شبکه‌ی محلی (مثلاً هات‌اسپات WPA) است و لایه‌ی رمزنگاری جداگانه‌ای ندارد؛ در شبکه‌ی باز و بدون رمز استفاده نکن. کد و رمزها روی گوشی با Android Keystore رمزنگاری ذخیره می‌شوند.",
        "چرا دستگاه من تأیید می‌خواهد؟" to "برای امنیت، هر دستگاه تازه قبل از استفاده از اینترنت میزبان باید توسط صاحب گوشی تأیید شود.",
        "با خاموش شدن صفحه اشتراک قطع می‌شود؟" to "نه. اشتراک با سرویس پیش‌زمینه و اعلان دائمی ادامه می‌دهد. در بعضی برندها (شیائومی، سامسونگ، هوآوی…) باید بهینه‌سازی باتری را برای HotShare خاموش کنی (منو ← تنظیمات عمومی ← باتری).",
        "چند دستگاه می‌توانند هم‌زمان وصل شوند؟" to "تا سقفی که در تنظیمات اشتراک تعیین می‌کنی (پیش‌فرض ۸)؛ بیشتر از آن رد می‌شوند تا گوشی داغ و کند نشود.",
        "چرا در ویندوز فقط بعضی برنامه‌ها از VPN استفاده می‌کنند؟" to "چون ویندوز از راه پروکسی وصل می‌شود. برنامه‌هایی که پروکسی ویندوز را نادیده می‌گیرند باید SOCKS5 را دستی روی 127.0.0.1 بگذارند.",
        "اگر برنامه‌ی ویندوز ناگهان بسته شود اینترنتم قطع می‌ماند؟" to "نه. دفعه‌ی بعد که باز شود پروکسی به حالت قبل برمی‌گردد؛ یا در تنظیمات ویندوز ← Network ← Proxy خاموشش کن.",
        "گوشی داغ شده است." to "برنامه هشدار می‌دهد. تعداد دستگاه‌ها یا سقف سرعت را کم کن، حالت کم‌مصرف را روشن کن و گوشی را خنک کن."
    ) else listOf(
        "Is the traffic encrypted?" to "The link between the two devices runs inside the local network (e.g. a WPA hotspot) and has no separate encryption layer; don't use an open, password-less network. Codes and passwords are stored on the phone encrypted with the Android Keystore.",
        "Why does my device need approval?" to "For safety, every new device must be approved by the phone's owner before it can use the host's internet.",
        "Does sharing stop when the screen turns off?" to "No. It runs as a foreground service with a permanent notification. On some brands (Xiaomi, Samsung, Huawei…) turn off battery optimization for HotShare (Menu → General → Battery).",
        "How many devices can connect at once?" to "Up to the limit you set in Sharing settings (default 8); more are refused so the phone does not overheat or slow down.",
        "Why do only some programs use the VPN on Windows?" to "Windows connects through a proxy. Programs that ignore the Windows proxy need SOCKS5 set manually to 127.0.0.1.",
        "If the Windows app closes suddenly, does my internet stay cut?" to "No. On its next start the proxy returns to its previous state; or switch it off in Windows Settings → Network → Proxy.",
        "The phone got hot." to "The app warns you. Reduce the number of devices or the speed cap, turn on low-power mode and let it cool."
    )
}
