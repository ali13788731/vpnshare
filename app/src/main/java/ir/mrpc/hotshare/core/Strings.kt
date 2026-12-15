package ir.mrpc.hotshare.core

/** All user-facing text. Persian when the system language is Persian, English otherwise. */
class Strings(val fa: Boolean) {
    companion object {
        fun system() = Strings(Prefs.lang == "fa")
    }

    private fun t(f: String, e: String) = if (fa) f else e

    val appName get() = t("هات‌شیر", "HotShare")
    val tagline get() = t("اشتراک امن اینترنت بین موبایل و کامپیوتر", "Share your internet safely between phones and computers")
    val designedBy get() = t("طراحی: مستر پی‌سی", "Designed by Mr.PC")

    // Navigation
    val navHome get() = t("خانه", "Home")
    val navMenu get() = t("منو", "Menu")
    val navHelp get() = t("راهنما", "Guide")
    val back get() = t("بازگشت", "Back")
    val cancel get() = t("انصراف", "Cancel")
    val ok get() = t("تأیید", "OK")
    val close get() = t("بستن", "Close")

    // Home
    val hello get() = t("خوش آمدید", "Welcome")
    val shareTitle get() = t("اشتراک اینترنت امن", "Share secure internet")
    val receiveTitle get() = t("دریافت اینترنت امن", "Receive secure internet")
    val on get() = t("روشن", "On")
    val off get() = t("خاموش", "Off")
    val active get() = t("فعال", "Active")

    // Host
    val hostTitle get() = t("اشتراک اینترنت امن", "Share secure internet")
    val stepVpn get() = t("اتصال امن", "Secure connection")
    val stepVisible get() = t("قابل مشاهده برای اطراف", "Visible to nearby")
    val hotspotAuto get() = t("هات‌اسپات خودکار آماده است", "Auto hotspot is ready")
    val hotspotSystem get() = t("هات‌اسپات گوشی روشن است", "Phone hotspot is on")
    val hotspotWaiting get() = t("در حال آماده‌سازی…", "Preparing…")
    val hotspotOff get() = t("هات‌اسپات خاموش است", "Hotspot is off")
    val openHotspot get() = t("روشن کردن", "Turn on")
    val hotspotNote get() = t(
        "اندروید اجازه نمی‌دهد برنامه‌ها هات‌اسپات گوشی را مستقیم روشن کنند. صفحه‌ی تنظیمات باز می‌شود؛ پس از روشن شدن، برنامه خودکار متوجه می‌شود.",
        "Android doesn't let apps switch the phone hotspot on directly. Settings will open; the app notices automatically once it's on.")
    val vpnOn get() = t("اتصال امن شما فعال است", "Your secure connection is active")
    val vpnOff get() = t("اتصال امن پیدا نشد", "No secure connection found")
    val vpnNote get() = t("اول برنامه اتصال امن خودت را باز و روشن کن، بعد به اینجا برگرد. اگر اتصال امن روشن نباشد، اینترنت دیگران بدون اتصال امن خارج می‌شود.", "Open your secure-connection app and turn it on first, then come back. Without a secure connection, others' traffic leaves unprotected.")
    val visibleOn get() = t("دستگاه‌های اطراف شما را می‌بینند", "Nearby devices can see you")
    val bleUnsupported get() = t("این گوشی از «دیده شدن با بلوتوث» پشتیبانی نمی‌کند؛ فقط با کیوآر یا کد می‌شود وصل شد.", "This phone can't be discovered over Bluetooth; others can only join with the QR or the code.")
    val bleUnsupportedShort get() = t("فقط با کیوآر یا کد", "QR or code only")
    val bleNoPerm get() = t("مجوز بلوتوث داده نشده است", "Bluetooth permission not granted")
    val bleOffState get() = t("بلوتوث خاموش است", "Bluetooth is off")
    val bleStarting get() = t("در حال فعال‌سازی…", "Starting…")
    val noWifiHw get() = t("این گوشی وای‌فای/هات‌اسپات ندارد", "This phone has no Wi-Fi / hotspot")
    val ownVpnBusy get() = t("در حال دریافت اینترنت امن هستی؛ هم‌زمان نمی‌شود اینترنت امن داد. اول اتصال را قطع کن.", "You're receiving secure internet right now; you can't share at the same time. Disconnect first.")
    val hostPortBusy get() = t("پورت اتصال را برنامه‌ی دیگری گرفته است. «کد جدید» بساز و دوباره شروع کن.", "The connection port is used by another app. Create a new code and start again.")
    val tabDevices get() = t("دستگاه‌ها", "Devices")
    val qrAfterStart get() = t("با شروع اشتراک، کیوآر هم ساخته می‌شود. کد را همین حالا هم می‌شود به دوستت داد.", "The QR appears once sharing starts. You can already give the code to your friend.")
    val waitingDevices get() = t("هنوز دستگاهی وصل نشده است؛ منتظر اتصال…", "No device connected yet; waiting…")
    fun deviceJoined(name: String) = t("«$name» وصل شد", "“$name” connected")
    fun connectedFor(min: Int) = if (min < 1) t("همین الان", "just now") else t("${n(min)} دقیقه پیش", "$min min ago")
    fun notifConnected(c: Int) = t("${n(c)} دستگاه متصل است — برای توقف دکمه‌ی زیر را بزن", if (c == 1) "1 device connected — tap stop to end" else "$c devices connected — tap stop to end")
    val connectedKeepsRunning get() = t("اتصال امن وصل است و ادامه دارد، مگر اینکه «قطع اتصال» را بزنی.", "The secure connection stays connected unless you tap Disconnect.")
    fun sharingNow(c: Int) = if (c > 0) t("در حال اشتراک — ${n(c)} دستگاه متصل", "Sharing — $c connected") else t("در حال اشتراک — منتظر دستگاه", "Sharing — waiting for a device")
    val stopShort get() = t("توقف", "Stop")
    val trustedCleared get() = t("دستگاه‌های مورد اعتماد پاک شدند", "Trusted devices cleared")
    val codeRegenerated get() = t("کد جدید ساخته شد", "New code created")
    val codeRegeneratedRestart get() = t("کد جدید ساخته شد و اشتراک دوباره شروع شد؛ دستگاه‌های قبلی باید دوباره وصل شوند", "New code created and sharing restarted; earlier devices must reconnect")
    val sharingBlocksReceive get() = t("الان در حال اشتراک‌گذاری هستی. برای دریافت اینترنت امن اول اشتراک را متوقف کن.", "You're sharing right now. Stop sharing before you receive secure internet.")
    val stopSharingBtn get() = t("توقف اشتراک", "Stop sharing")
    val distVeryNear get() = t("خیلی نزدیک", "Very close")
    val distNear get() = t("نزدیک", "Close")
    val distFar get() = t("دورتر", "Farther")
    val startShare get() = t("شروع اشتراک", "Start sharing")
    val stopShare get() = t("توقف اشتراک", "Stop sharing")
    val sharing get() = t("در حال اشتراک‌گذاری", "Sharing now")
    val scanHint get() = t("این کیوآر را روی گوشی دوم اسکن کنید", "Scan this QR on the other phone")
    val codeLabel get() = t("کد اتصال", "Connection code")
    val copy get() = t("کپی", "Copy")
    val copied get() = t("کپی شد", "Copied")
    val newCode get() = t("کد جدید", "New code")
    val devices get() = t("دستگاه", "Devices")
    val upload get() = t("ارسال", "Sent")
    val download get() = t("دریافت", "Received")
    val wifiNetwork get() = t("شبکه‌ی وای‌فای", "Wi-Fi network")
    val wifiPassword get() = t("رمز وای‌فای", "Wi-Fi password")
    val approveTitle get() = t("درخواست اتصال", "Connection request")
    val approveBody get() = t("می‌خواهد از اتصال امن شما استفاده کند.", "wants to use your secure internet.")
    val allow get() = t("اجازه", "Allow")
    val deny get() = t("رد کردن", "Deny")
    val allowOnce get() = t("اجازه همین بار", "Allow this time")
    val allowAlways get() = t("اجازه برای همیشه", "Always allow")
    val forgetTrusted get() = t("فراموش کردن دستگاه‌های مورد اعتماد", "Forget trusted devices")
    fun trustedCount(n: Int) = t("$n دستگاه مورد اعتماد", "$n trusted device(s)")
    val notifAskTitle get() = t("درخواست اتصال جدید", "New connection request")

    // Receive / radar
    val searching get() = t("در حال جستجوی دستگاه‌های اطراف…", "Looking for devices nearby…")
    val tapToConnect get() = t("برای اتصال لمس کنید", "Tap to connect")
    val nothingFound get() = t("دستگاهی پیدا نشد. با کیوآر یا کد وصل شوید.", "No device found. Connect with a QR or a code.")
    val scanQr get() = t("اسکن کیوآر", "Scan QR")
    val enterCode get() = t("وارد کردن کد", "Enter code")
    val permNearby get() = t("برای پیدا کردن دستگاه‌های اطراف، مجوز «دستگاه‌های اطراف» لازم است.", "Allow “Nearby devices” so we can find phones around you.")
    val permGrant get() = t("اجازه دادن", "Grant access")
    val btOffNote get() = t("بلوتوث خاموش است.", "Bluetooth is off.")
    val btTurnOn get() = t("روشن کردن بلوتوث", "Turn on Bluetooth")

    // Scanner
    val scanTitle get() = t("اسکن کیوآر", "Scan QR")
    val scanPrompt get() = t("کیوآر را داخل کادر قرار دهید", "Point the camera at the QR code")
    val scanInvalid get() = t("این کیوآر مربوط به هات‌شیر نیست", "This isn't a HotShare QR code")
    val camPerm get() = t("برای اسکن کیوآر دسترسی به دوربین لازم است.", "Camera access is needed to scan the QR code.")
    val torch get() = t("چراغ قوه", "Torch")

    // Code entry
    val codeTitle get() = t("کد ۸ رقمی", "8-digit code")
    val codeSub get() = t("کدی که روی گوشی میزبان نمایش داده می‌شود را وارد کنید", "Type the code shown on the host phone")

    // Connect flow
    val connectingTo get() = t("در حال اتصال به", "Connecting to")
    val stageRequest get() = t("درخواست از میزبان", "Asking the host")
    val stageWifi get() = t("اتصال به وای‌فای", "Joining Wi-Fi")
    val stageVerify get() = t("بررسی میزبان و کد", "Checking host & code")
    val stageTunnel get() = t("ساخت تونل امن", "Creating secure tunnel")
    val connected get() = t("متصل شدید", "You're connected")
    fun routedVia(h: String) = if (fa) "اینترنت شما از اتصال امن «$h» عبور می‌کند" else "Your traffic goes through $h's secure connection"
    val duration get() = t("مدت اتصال", "Duration")
    val disconnect get() = t("قطع اتصال", "Disconnect")
    val retry get() = t("تلاش دوباره", "Try again")
    val failedTitle get() = t("اتصال برقرار نشد", "Couldn't connect")

    val errCode get() = t("کد اشتباه است یا میزبان کد را عوض کرده. کد جدید را بگیر.", "Wrong code, or the host changed it. Get the new code.")
    val errUnreach get() = t("میزبان در دسترس نیست. مطمئن شوید میزبان اشتراک را شروع کرده است.", "Host not reachable. Make sure the host has started sharing.")
    val errNative get() = t("موتور تونل در این نسخه نصب نشده یا اجرا نشد.", "The tunnel engine is missing or failed to start.")
    val errVpn get() = t("مجوز اتصال امن داده نشد.", "The secure-connection permission was not granted.")
    val errLost get() = t("ارتباط با میزبان قطع شد.", "Connection to the host was lost.")
    val errWifiPass get() = t("به وای‌فای میزبان وصل نشد. رمز هات‌اسپات اشتباه است یا عوض شده، یا میزبان دور است.", "Couldn't join the host's Wi-Fi. The hotspot password is wrong or was changed, or the host is out of range.")
    val errWifiLost get() = t("از وای‌فای میزبان جدا شدی (هات‌اسپات خاموش شد، دور شدی یا رمزش عوض شد).", "You left the host's Wi-Fi (hotspot turned off, out of range, or its password changed).")
    val errHostStopped get() = t("وای‌فای وصل است ولی میزبان اشتراک را متوقف کرده یا اتصال امن را بسته است.", "Wi-Fi is fine, but the host stopped sharing or closed the secure connection.")
    val openWifiSettings get() = t("باز کردن تنظیمات وای‌فای", "Open Wi-Fi settings")
    val errQr get() = t("کیوآر نامعتبر است.", "Invalid QR code.")
    val errDenied get() = t("میزبان درخواست را رد کرد یا پاسخ نداد.", "The host declined or didn't answer.")
    val errBle get() = t("ارتباط بلوتوثی با میزبان برقرار نشد. دوباره تلاش کنید یا از کیوآر استفاده کنید.", "Couldn't reach the host over Bluetooth. Try again or use the QR code.")
    val errWifi get() = t("اتصال به وای‌فای میزبان انجام نشد.", "Couldn't join the host's Wi-Fi.")
    val errCanceled get() = t("اتصال لغو شد.", "Connection canceled.")

    // Menu / settings
    val menuTitle get() = t("منو", "Menu")
    val theme get() = t("پوسته", "Theme")
    val themeSystem get() = t("سیستم", "System")
    val themeLight get() = t("روشن", "Light")
    val themeDark get() = t("تیره", "Dark")
    val autoHotspot get() = t("هات‌اسپات خودکار", "Auto hotspot")
    val autoHotspotDesc get() = t("هات‌اسپات اختصاصی برنامه را خودکار می‌سازد", "Creates an app hotspot automatically")
    val autoStart get() = t("شروع خودکار اشتراک", "Auto-start sharing")
    val autoStartDesc get() = t("وقتی هات‌اسپات روشن شد", "When your hotspot turns on")
    val autoApprove get() = t("تأیید خودکار دستگاه‌ها", "Approve devices automatically")
    val autoApproveDesc get() = t("بدون پرسیدن، اتصال دستگاه‌های نزدیک را بپذیر", "Accept nearby devices without asking")
    val hotspotDetails get() = t("مشخصات هات‌اسپات", "Hotspot details")
    val hotspotDetailsDesc get() = t("نام و رمز هات‌اسپات گوشی را یک‌بار ذخیره کنید", "Save your phone hotspot name and password once")
    val keepOn get() = t("روشن ماندن صفحه", "Keep screen on")
    val keepOnDesc get() = t("هنگام اشتراک یا اتصال", "While sharing or connected")
    val battery get() = t("بهینه‌سازی باتری", "Battery optimization")
    val batteryDesc get() = t("برای اینکه اشتراک در پس‌زمینه قطع نشود", "So sharing isn't stopped in the background")
    val regen get() = t("ساخت کد جدید", "Generate new code")
    val regenDesc get() = t("دستگاه‌های قبلی دیگر نمی‌توانند وصل شوند", "Previously paired devices can no longer connect")
    val save get() = t("ذخیره", "Save")
    val privacyTitle get() = t("حریم خصوصی", "Privacy")
    val aboutTitle get() = t("درباره‌ی برنامه", "About")
    val version get() = t("نسخه", "Version")
    val privacy get() = t(
        "هات‌شیر هیچ داده‌ای جمع‌آوری نمی‌کند، تبلیغ ندارد و به سرور خارجی وصل نمی‌شود. ترافیک فقط بین دو گوشی و با کد اتصال رد‌وبدل می‌شود. کد را فقط به افراد مورد اعتماد بدهید.",
        "HotShare collects no data, shows no ads and talks to no external server. Traffic only flows between the two phones, protected by the pairing code. Share the code only with people you trust.")

    // Notifications
    val notifTitle get() = t("هات‌شیر در حال اشتراک‌گذاری است", "HotShare is sharing your internet")
    val notifText get() = t("برای توقف، دکمه‌ی زیر را بزنید", "Tap stop to end sharing")
    // Device dashboard
    val disconnectDevice get() = t("قطع اتصال", "Disconnect")
    val blockDevice get() = t("مسدود کردن", "Block")
    val unblockDevice get() = t("رفع مسدودی", "Unblock")
    val priorityHigh get() = t("اولویت بالا", "High priority")
    val priorityNormal get() = t("اولویت عادی", "Normal priority")
    val waitingApproval get() = t("در انتظار تأیید شما", "Waiting for your approval")
    val overQuotaLabel get() = t("سقف حجم تمام شد", "Data limit reached")
    val unlimited get() = t("نامحدود", "Unlimited")
    fun pingLabel(ms: Int) = if (ms < 0) "—" else digits("$ms") + t(" میلی‌ثانیه", " ms")
    val speedNow get() = t("سرعت لحظه‌ای", "Live speed")
    val deviceHot get() = t("گوشی داغ شده؛ سرعت اشتراک ممکن است کم شود. گوشی را خنک کنید.", "The phone is hot; sharing may slow down. Let it cool.")
    val clientNotifTitle get() = t("هات‌شیر — دریافت اینترنت امن", "HotShare — receiving secure internet")
    val clientConnecting get() = t("در حال اتصال…", "Connecting…")
    val clientConnected get() = t("متصل است؛ اینترنت از اتصال امن میزبان می‌آید", "Connected; internet comes through the host's secure connection")
    val clientReconnecting get() = t("ارتباط قطع شد؛ در حال اتصال مجدد…", "Connection lost; reconnecting…")
    // Windows installer
    val winTitle get() = t("نسخه‌ی ویندوز", "Windows version")
    val winMenuDesc get() = t("فایل نصب واقعی را ذخیره یا برای کامپیوتر بفرست", "Save the real installer or send it to a PC")
    val winWhat get() = t("هر دو نسخه هم اینترنت امن می‌گیرند و هم می‌دهند. بسته‌ی زیپ شامل برنامه‌ی گوشی هم هست تا کامپیوتر بتواند آن را به گوشی‌های دیگر بدهد.", "Both versions receive and share secure internet. The zip also carries the phone app, so the computer can hand it to other phones.")
    val winSaved get() = t("فایل نصب ذخیره شد", "Installer saved")
    val winSaveFailed get() = t("ذخیره انجام نشد", "Could not save")
    val winMissing get() = t("فایل نصب ویندوز در این نسخه‌ی برنامه نیست.", "The Windows installer is not included in this build.")
    val winStepsTitle get() = t("بعد از انتقال به کامپیوتر", "After it reaches the computer")
    val winSteps get() = t("۱) فایل زیپ را روی کامپیوتر باز کنید: راست‌کلیک ← استخراج همه.\n۲) نصبی: برنامه‌ی نصب را اجرا کنید. پرتابل: خود برنامه را اجرا کنید.\n۳) اگر ویندوز هشدار داد، «راهنما ← خطاها و مشکلات» را ببینید.", "1) Open the zip on the computer: right-click → Extract all.\n2) Installer: run the setup program. Portable: run the program itself.\n3) If Windows warns, see Guide → Errors and problems.")
    // Sharing limits / power
    val allowPrivate get() = t("اجازه‌ی دسترسی به شبکه‌های خصوصی", "Allow private networks")
    val allowPrivateDesc get() = t("خاموش (امن‌تر): دستگاه‌های دریافت‌کننده نمی‌توانند به خود گوشی یا شبکه‌ی محلی (نشانی‌های ۱۰ و ۱۹۲٫۱۶۸) برسند.", "Off (safer): receivers cannot reach this phone itself or local networks (10.x, 192.168.x).")
    val appliesNextStart get() = t("با شروع بعدی اشتراک اعمال می‌شود", "Applies the next time sharing starts")
    val maxDevicesDesc get() = t("دستگاه‌های بیشتر رد می‌شوند و منابع گوشی حفظ می‌شود.", "Extra devices are refused to protect the phone.")
    val globalLimitDesc get() = t("همین حالا اعمال می‌شود (دستگاه‌های با اولویت بالا مستثنا هستند).", "Applies immediately (high-priority devices are exempt).")
    val quietWarnings get() = t("بی‌صدا کردن هشدار حجم", "Silence data-limit warnings")
    val quietWarningsDesc get() = t("اعلان «نزدیک سقف حجم» نمایش داده نشود.", "Don't show “close to data limit” notifications.")
    val lowPower get() = t("حالت کم‌مصرف", "Low-power mode")
    val lowPowerDesc get() = t("وضعیت را کندتر به‌روز می‌کند تا باتری کمتر مصرف شود.", "Refreshes status less often to save battery.")
    // Guide + troubleshooting
    val dgTitle get() = t("عیب‌یابی", "Troubleshooting")
    val dgMenuDesc get() = t("بررسی اتصال امن، باتری، مجوزها و گزارش فنی", "Check secure connection, battery, permissions; technical report")
    val dgRecheck get() = t("بررسی دوباره", "Check again")
    val dgShare get() = t("اشتراک گزارش فنی", "Share technical report")
    val dgPrivacy get() = t("گزارش شامل کد، رمز، نام دستگاه‌ها و محتوای ترافیک نیست.", "The report contains no codes, passwords, device names or traffic.")
    val dgVpn get() = t("اتصال امن روی این گوشی روشن است", "A secure connection is on this phone")
    val dgVpnFix get() = t("برای اشتراک‌گذاری، اول اتصال امن را روی گوشی میزبان روشن کن. (روی گوشی دریافت‌کننده، اتصال امن دیگری نباید روشن باشد.)", "To share, turn on the secure connection on the host phone first. (On the receiving phone no other secure connection may be on.)")
    val dgBattery get() = t("بهینه‌سازی باتری برای هات‌شیر خاموش است", "Battery optimization is off for HotShare")
    val dgBatteryFix get() = t("ممکن است سیستم با خاموش شدن صفحه برنامه را متوقف کند. منو ← تنظیمات عمومی ← باتری را باز کن و هات‌شیر را «بدون محدودیت» کن.", "The system may stop the app when the screen is off. Menu → General → Battery and set HotShare to “Unrestricted”.")
    val dgNotif get() = t("مجوز اعلان‌ها", "Notification permission")
    val dgNotifFix get() = t("بدون آن وضعیت و دکمه‌ی توقف در اعلان دیده نمی‌شود. از تنظیمات برنامه ← اعلان‌ها روشنش کن.", "Without it the status and stop button are not shown. Enable it in App settings → Notifications.")
    val dgBt get() = t("مجوز بلوتوث / دستگاه‌های نزدیک", "Bluetooth / nearby devices permission")
    val dgBtFix get() = t("فقط برای رادار لازم است؛ می‌توانی از کیوآر یا کد استفاده کنی یا مجوز را از تنظیمات برنامه بدهی.", "Only needed for the radar; use QR or code, or grant it in App settings.")
    val dgCamera get() = t("مجوز دوربین", "Camera permission")
    val dgCameraFix get() = t("فقط برای اسکن کیوآر لازم است و هنگام اسکن درخواست می‌شود.", "Only needed to scan a QR; it is requested when you scan.")
    val dgHost get() = t("اشتراک در حال اجراست", "Sharing is running")
    val dgHostFix get() = t("اگر قصد اشتراک داری: «اشتراک اینترنت امن» ← «شروع اشتراک».", "If you want to share: “Share secure internet” → “Start sharing”.")
    val dgHostVpn get() = t("اتصال امن میزبان فعال است", "The host secure connection is active")
    val dgHostVpnFix get() = t("اتصال امن گوشی قطع شده؛ دستگاه‌های دیگر اینترنت امن نمی‌گیرند. اتصال امن را دوباره وصل کن.", "The phone's secure connection is off; other devices get no secure internet. Reconnect the secure connection.")
    val dgHot get() = t("دمای گوشی عادی است", "Phone temperature is normal")
    val quotaNear get() = t("نزدیک سقف حجم این دستگاه شده‌اید", "This device is close to its data limit")
    val quotaReached get() = t("سقف حجم این دستگاه تمام شد و اتصال قطع شد", "This device reached its data limit and was disconnected")
    val trialOver get() = t("۳۰۰ مگابایت رایگان این برنامه تمام شد. برای ادامه، از «اشتراک من» در منو، اشتراک ماهانه یا سالانه بخرید.", "This app's 300 MB free trial is used up. Buy a monthly or yearly subscription from \"My subscription\" in the menu to continue.")
    val notifStop get() = t("توقف", "Stop")

    // ───────────── Numbers ─────────────
    fun n(i: Int): String =
        if (fa) i.toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("") else i.toString()

    // ───────────── Language ─────────────
    val language get() = t("زبان", "Language")
    val langFa get() = "فارسی"
    val langEn get() = "English"
    val secLook get() = t("زبان و ظاهر", "Language & look")

    // ───────────── Fix-it actions ─────────────
    val fixTurnOn get() = t("روشن کردن", "Turn on")
    val fixGrant get() = t("اجازه دادن", "Allow")
    val fixOpen get() = t("باز کردن", "Open")
    val tapToFix get() = t("لمس کن تا روشن شود", "Tap to turn on")
    val wifiOffNote get() = t("وای‌فای خاموش است؛ برای اتصال به میزبان لازم است.", "Wi-Fi is off. It's needed to join the host.")
    val turnOnWifi get() = t("روشن کردن وای‌فای", "Turn on Wi-Fi")

    // ───────────── Setup screen ─────────────
    val setupTitle get() = t("آماده‌سازی دستگاه", "Get your phone ready")
    val setupIntro get() = t(
        "اندروید اجازه نمی‌دهد برنامه‌ها بی‌صدا بلوتوث یا وای‌فای را روشن کنند. برای هر مورد نارنجی دکمه‌اش را بزن؛ پنجره‌ی خود اندروید باز می‌شود و فقط «اجازه» را بزن.",
        "Android doesn't let apps switch Bluetooth or Wi-Fi on silently. Tap the button on any orange item; Android shows its own prompt and you just tap Allow.")
    val setupReceiverTitle get() = t("اگر می‌خواهی اینترنت امن بگیری", "If you want to get secure internet")
    val setupHostTitle get() = t("اگر می‌خواهی اینترنت امن بدهی", "If you want to share secure internet")
    val setupAllReady get() = t("همه‌چیز آماده است", "All set")
    val reqNearby get() = t("مجوز دستگاه‌های اطراف", "Nearby devices permission")
    val reqNearbyDesc get() = t("برای پیدا کردن گوشی‌های نزدیک", "To find phones around you")
    val reqHostPerm get() = t("مجوزهای اشتراک", "Sharing permissions")
    val reqHostPermDesc get() = t("بلوتوث، هات‌اسپات و اعلان", "Bluetooth, hotspot and notifications")
    val reqBluetooth get() = t("بلوتوث", "Bluetooth")
    val reqBluetoothClientDesc get() = t("تا میزبان روی رادار پیدا شود", "So the host shows up on the radar")
    val reqBluetoothHostDesc get() = t("تا گوشی‌های اطراف تو را ببینند", "So nearby phones can see you")
    val reqWifi get() = t("وای‌فای", "Wi-Fi")
    val reqWifiDesc get() = t("برای وصل شدن به هات‌اسپات میزبان", "To join the host's hotspot")
    val reqCamera get() = t("دوربین", "Camera")
    val reqCameraDesc get() = t("فقط برای اسکن کیوآر (اختیاری)", "Only for scanning QR codes (optional)")
    val reqVpn get() = t("اتصال امن روشن", "Secure connection on")
    val reqVpnDesc get() = t("برنامه اتصال امن خودت را روشن کن", "Turn on your own secure-connection app")
    val reqHotspot get() = t("هات‌اسپات", "Hotspot")
    val reqHotspotDesc get() = t("اگر هات‌اسپات خودکار کار نکرد، دستی روشنش کن", "If the auto hotspot doesn't work, turn it on manually")
    val reqBattery get() = t("بهینه‌سازی باتری", "Battery optimization")
    val reqBatteryDesc get() = t("تا اشتراک در پس‌زمینه قطع نشود (پیشنهادی)", "So sharing isn't stopped in the background (recommended)")

    // ───────────── Privacy screen ─────────────
    val privacyIntro get() = t("چه چیزی با اطلاعات تو اتفاق می‌افتد؟", "What happens to your data?")

    // ───────────── Menu pages ─────────────
    val menuSetupDesc get() = t("بلوتوث، وای‌فای، مجوزها و اتصال امن", "Bluetooth, Wi-Fi, permissions and secure connection")
    val menuShare get() = t("تنظیمات اشتراک", "Sharing settings")
    val menuShareDesc get() = t("هات‌اسپات، تأیید دستگاه‌ها، کد اتصال", "Hotspot, approvals, connection code")
    val menuLookDesc get() = t("زبان و پوسته", "Language and theme")
    val menuGeneral get() = t("عمومی", "General")
    val menuGeneralDesc get() = t("صفحه و باتری", "Screen and battery")

    // ───────────── Wi-Fi guide (receiver) ─────────────
    val wgTitle get() = t("به وای‌فای میزبان وصل شو", "Join the host's Wi-Fi")
    val wgNetwork get() = t("نام وای‌فای", "Wi-Fi name")
    val wgPassword get() = t("رمز", "Password")
    val wgUnknownName get() = t("هات‌اسپات گوشی میزبان", "The host phone's hotspot")
    val wgAskName get() = t("نامش را از میزبان بپرس؛ میزبان آن را در صفحه‌ی «اشتراک اینترنت امن» می‌بیند.", "Ask the host for its name; the host sees it on the Share secure internet screen.")
    fun wgSteps(name: String?, hasPass: Boolean): List<String> = if (fa) listOf(
        "دکمه‌ی «باز کردن تنظیمات وای‌فای» را بزن.",
        if (name != null) "«$name» را انتخاب کن." else "هات‌اسپات گوشی میزبان را انتخاب کن.",
        if (hasPass) "رمز بالا را وارد کن و وصل شو." else "رمز را از میزبان بگیر، وارد کن و وصل شو.",
        "به برنامه برگرد؛ خودش ادامه می‌دهد."
    ) else listOf(
        "Tap “Open Wi-Fi settings”.",
        if (name != null) "Pick “$name”." else "Pick the host phone's hotspot.",
        if (hasPass) "Enter the password above and connect." else "Get the password from the host, enter it and connect.",
        "Come back to the app; it continues by itself."
    )
    val wgWaiting get() = t("منتظر وصل شدن تو به آن وای‌فای هستم و خودکار بررسی می‌کنم…", "Waiting for you to join it; checking automatically…")
    val wgNoWifi get() = t("الان به هیچ وای‌فایی وصل نیستی.", "You're not on any Wi-Fi right now.")
    val wgRight get() = t("درسته! به هات‌اسپات گوشی اول وصلی. دارم بررسی می‌کنم…", "Correct! You're on the other phone's hotspot. Checking…")
    fun wgWrong(cur: String, exp: String) = t("«$cur» هات‌اسپات کسی که VPN می‌دهد نیست! این وای‌فای اشتباه است. به «$exp» وصل شو.", "“$cur” is NOT the hotspot of the person sharing the VPN. Wrong Wi-Fi! Join “$exp”.")
    fun wgUnsure(cur: String) = t("الان به «$cur» وصلی. مطمئن شو این هات‌اسپات گوشی اول است، نه وای‌فای دیگری.", "You're on “$cur”. Make sure this is the sharing phone's hotspot and not another Wi-Fi.")
    val wgRetryAuto get() = t("تلاش دوباره برای اتصال خودکار", "Try joining automatically again")
    fun wgReason(r: ir.mrpc.hotshare.client.WifiReason, expected: String?, current: String?): String {
        val e = expected ?: ""
        val c = current ?: ""
        return when (r) {
            ir.mrpc.hotshare.client.WifiReason.NOT_CONNECTED ->
                t("الان به هیچ وای‌فایی وصل نیستی.", "You're not on any Wi-Fi right now.")
            ir.mrpc.hotshare.client.WifiReason.WRONG_NETWORK ->
                if (expected != null && current != null) t("الان به «$c» وصلی، ولی باید به «$e» وصل شوی.", "You're on “$c”, but you must be on “$e”.")
                else if (current != null) t("الان به «$c» وصلی و میزبان آنجا نیست.", "You're on “$c” and the host isn't there.")
                else t("وای‌فای فعلی‌ات هات‌اسپات میزبان نیست.", "Your current Wi-Fi isn't the host's hotspot.")
            ir.mrpc.hotshare.client.WifiReason.JOIN_FAILED ->
                t("اتصال خودکار به «$e» انجام نشد. رمز اشتباه است یا میزبان آن را عوض کرده، یا گوشی میزبان دور است.", "Joining “$e” automatically failed. The password is wrong or was changed by the host, or the host is out of range.")
            ir.mrpc.hotshare.client.WifiReason.NOT_HOST ->
                t("به یک وای‌فای وصلی ولی گوشی میزبان در آن پیدا نشد. مطمئن شو به هات‌اسپات میزبان وصلی و میزبان «شروع اشتراک» را زده است.", "You're on a Wi-Fi but the host phone wasn't found on it. Make sure you joined the host's hotspot and the host tapped Start sharing.")
        }
    }

    // ───────────── Host: hotspot name ─────────────
    val hostHotspotName get() = t("نام هات‌اسپات", "Hotspot name")
    val hostHotspotNotSet get() = t("ثبت نشده", "Not set")
    val hostHotspotEdit get() = t("ثبت", "Set")
    val hostHotspotHint get() = t("نام و رمز هات‌اسپات را ثبت کن تا گوشی دوم نام را ببیند و بتواند خودکار وصل شود.", "Save the hotspot name and password so the other phone sees the name and can join automatically.")

    // ---- Two connection modes: phone / computer ----
    val menuSecConnect get() = t("اتصال", "Connection")
    val menuSecApp get() = t("برنامه", "App")
    val menuSecAbout get() = t("اطلاعات", "Info")
    val pasteLink get() = t("چسباندن لینک", "Paste link")
    val linkInvalid get() = t("لینک معتبر نیست. پیوند هات‌شیر را کپی کن.", "Not a valid link. Copy a hotshare:// link.")
    fun reconnectTo(n: String) = t("اتصال دوباره به $n", "Reconnect to $n")
    val copyLink get() = t("کپی لینک", "Copy link")
    val stepNetwork get() = t("شبکه", "Network")
    val shareOverWifi get() = t("روی همین وای‌فای هم می‌شود اشتراک داد", "Sharing over this Wi-Fi works too")
    val shareOverWifiNote get() = t("دستگاه دیگر باید به همین وای‌فای وصل باشد.", "The other device must be on this same Wi-Fi.")
    val pickMode get() = t("چه چیزی را به چه چیزی وصل می‌کنید؟", "What are you connecting?")
    val modePP get() = t("گوشی به گوشی", "Phone to phone")
    val modePPDesc get() = t("یک گوشی اینترنت امن می‌دهد، دیگری می‌گیرد", "One phone shares, the other receives")
    val modePC get() = t("گوشی به کامپیوتر", "Phone to computer")
    val modePCDesc get() = t("این گوشی اینترنت امن می‌دهد، کامپیوتر می‌گیرد", "This phone shares, the computer receives")
    val modeCP get() = t("کامپیوتر به گوشی", "Computer to phone")
    val modeCPDesc get() = t("کامپیوتر اینترنت امن می‌دهد، این گوشی می‌گیرد", "The computer shares, this phone receives")
    val modeCC get() = t("کامپیوتر به کامپیوتر", "Computer to computer")
    val modeCCDesc get() = t("با نسخه‌ی ویندوز", "With the Windows version")
    val whichPhone get() = t("این گوشی کدام طرف است؟", "Which side is this phone?")
    val onNetwork get() = t("در شبکه", "On the network")
    val notConnectedTitle get() = t("وصل نشدید؟", "Not connected?")
    val otherWays get() = t("روش‌های دیگر", "Other ways")
    val senderIp get() = t("آی‌پی فرستنده", "Sender IP")
    val tabQr get() = t("کیوآر", "QR")
    val tabCode get() = t("کد", "Code")
    val myIp get() = t("آی‌پی این گوشی", "This phone’s IP")
    val turnOffAuto get() = t("خاموش کردن بعد از توقف", "Switch off after stopping")
    val turnOffAutoDesc get() = t("بلوتوث خاموش می‌شود و بقیه پیشنهاد می‌شوند", "Bluetooth goes off and the rest is offered")
    val stoppedTitle get() = t("اشتراک متوقف شد", "Sharing stopped")
    val stoppedStillOn get() = t("این‌ها هنوز روشن‌اند. اندروید اجازه نمی‌دهد برنامه خودش خاموششان کند؛ با هر دکمه صفحه‌ی مربوط باز می‌شود.", "These are still on. Android doesn’t let an app switch them off by itself; each button opens the right page.")
    val stoppedAllOff get() = t("همه چیز خاموش است.", "Everything is off.")
    val offHotspot get() = t("خاموش کردن هات‌اسپات", "Turn off hotspot")
    val offBluetooth get() = t("خاموش کردن بلوتوث", "Turn off Bluetooth")
    val offWifi get() = t("خاموش کردن وای‌فای", "Turn off Wi-Fi")
    val offVpn get() = t("خاموش کردن اتصال امن", "Turn off secure connection")
    val done get() = t("تمام", "Done")
    val problems get() = t("خطاها و مشکلات", "Errors and problems")

    /** Persian digits in the Persian interface (codes and addresses included). */
    fun digits(x: String): String = if (!fa) x else x.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
    val maxDevicesLabel get() = t("حداکثر دستگاه هم‌زمان", "Max devices at once")
    val globalLimitLabel get() = t("سقف سرعت کل", "Total speed cap")
    val speedWord get() = t("سرعت", "Speed")
    val dataWord get() = t("حجم", "Data")
    val lockedByShare get() = t("اشتراک روشن است؛ اول آن را متوقف کنید.", "Sharing is on; stop it first.")
    val lockedByReceive get() = t("دریافت روشن است؛ اول آن را قطع کنید.", "Receiving is on; disconnect it first.")
    val winInstTitle get() = t("نصبی (پیشنهادی)", "Installer (recommended)")
    val winInstDesc get() = t("مثل برنامه‌های معمولی نصب می‌شود، در منوی شروع ویندوز می‌آید و بعداً از «برنامه‌ها» حذف می‌شود.", "Installs like any program, appears in the Start menu, and is removed later from “Apps”.")
    val winPortTitle get() = t("پرتابل (بدون نصب)", "Portable (no install)")
    val winPortDesc get() = t("نیازی به نصب ندارد: باز کنید و اجرا کنید. می‌توانید روی فلش هم بگذارید و روی هر کامپیوتری ببرید. برای حذف، فقط پوشه را پاک کنید.", "Needs no installation: open it and run it. You can keep it on a USB stick and take it to any computer. To remove it, just delete the folder.")
    val winUnsure get() = t("مطمئن نیستید؟ «نصبی» را بردارید.", "Not sure? Take the installer.")
    val winSaveZip get() = t("ذخیره در گوشی", "Save on phone")
    val winShareZip get() = t("ارسال به کامپیوتر", "Send to computer")
    val apkTitle get() = t("برنامه‌ی گوشی", "The phone app")
    val apkDesc get() = t("همین برنامه را برای گوشی دیگر بفرستید (بلوتوث، اشتراک نزدیک یا پیام‌رسان).", "Send this very app to another phone (Bluetooth, Nearby Share or a messenger).")
    val apkSend get() = t("ارسال به گوشی دیگر", "Send to another phone")
    val guideWinT get() = t("نسخه‌ی ویندوز", "The Windows version")
    val guideWinD get() = t("برنامه‌ی کامپیوتر را از اینجا به کامپیوتر بفرستید.", "Send the computer program from here to the computer.")
    val guideWinBtn get() = t("ارسال نسخه‌ی ویندوز", "Send the Windows version")
    val guideApkD get() = t("روی گوشی دوم هم برنامه باید نصب باشد. از اینجا برایش بفرستید.", "The second phone needs the app too. Send it from here.")
    fun maxDevicesValue(c: Int) = digits("$c")
    fun speedOption(kb: Int) = if (kb <= 0) unlimited else if (kb >= 1024) digits("${kb / 1024}") + t(" مگابایت بر ثانیه", " MB/s") else digits("$kb") + t(" کیلوبایت بر ثانیه", " KB/s")
    fun quotaOption(b: Long) = if (b <= 0) unlimited else if (b >= 1L shl 30) digits("${b shr 30}") + t(" گیگابایت", " GB") else digits("${b shr 20}") + t(" مگابایت", " MB")

    // ───── Access (Bazaar), subscription, monitoring ─────
    fun gateMsg(g: ir.mrpc.hotshare.core.Gate) = when (g) {
        ir.mrpc.hotshare.core.Gate.TRIAL_OVER -> trialOver
        ir.mrpc.hotshare.core.Gate.NO_INTERNET -> gateNoNetBody
        ir.mrpc.hotshare.core.Gate.NO_BAZAAR -> gateNoBazaarBody
        ir.mrpc.hotshare.core.Gate.BAZAAR_ERROR -> gateErrBody
        else -> gateCheckingBody
    }
    val gateCheckingTitle get() = t("در حال بررسی با کافه‌بازار…", "Checking with Cafe Bazaar…")
    val gateCheckingBody get() = t("چند لحظه صبر کنید؛ هات‌شیر وضعیت شما را از کافه‌بازار می‌پرسد.", "Please wait; HotShare is asking Cafe Bazaar about your account.")
    val gateNoNetTitle get() = t("اینترنت روشن نیست", "No internet")
    val gateNoNetBody get() = t("برای استفاده از هات‌شیر باید اینترنت گوشی روشن باشد تا برنامه به کافه‌بازار وصل شود. اینترنت را روشن کنید و دوباره امتحان کنید.", "HotShare needs the phone's internet to connect to Cafe Bazaar. Turn the internet on and try again.")
    val gateNoBazaarTitle get() = t("کافه‌بازار پیدا نشد", "Cafe Bazaar not found")
    val gateNoBazaarBody get() = t("برنامه برای راه‌اندازی باید به کافه‌بازار وصل شود. کافه‌بازار را نصب یا به‌روزرسانی کنید، وارد حساب خود شوید و دوباره امتحان کنید.", "To start, the app must connect to Cafe Bazaar. Install or update Cafe Bazaar, sign in, then try again.")
    val gateErrTitle get() = t("اتصال به کافه‌بازار برقرار نشد", "Couldn't reach Cafe Bazaar")
    val gateErrBody get() = t("کافه‌بازار پاسخ نداد. مطمئن شوید وارد حساب بازار هستید و اینترنت کار می‌کند، سپس دوباره امتحان کنید.", "Cafe Bazaar did not answer. Make sure you are signed in and the internet works, then try again.")
    val gateTrialTitle get() = t("تست رایگان تمام شد", "Free trial finished")
    val gateRetry get() = t("تلاش دوباره", "Try again")
    val gateOpenBazaar get() = t("باز کردن کافه‌بازار", "Open Cafe Bazaar")
    val gateStopNote get() = t("تا خرید اشتراک، اشتراک‌گذاری و دریافت اینترنت متوقف است.", "Sharing and receiving stay off until you subscribe.")
    val subTitle get() = t("اشتراک", "Subscription")
    val subMy get() = t("اشتراک من", "My subscription")
    val subMyDesc get() = t("خرید، وضعیت و حجم تست", "Buy, status and trial data")
    val subActive get() = t("اشتراک شما فعال است", "Your subscription is active")
    val subActiveDesc get() = t("اشتراک از طریق کافه‌بازار خریداری شده است. از هات‌شیر بدون محدودیت حجم لذت ببرید.", "Bought through Cafe Bazaar. Enjoy HotShare with no data limit.")
    val subTrialTitle get() = t("تست رایگان", "Free trial")
    fun subTrialUsed(used: Long, limit: Long) = if (fa) "${digits((used shr 20).toString())} از ${digits((limit shr 20).toString())} مگابایت مصرف شده" else "${used shr 20} of ${limit shr 20} MB used"
    fun subTrialLeft(left: Long) = if (fa) "${digits((left shr 20).toString())} مگابایت باقی مانده" else "${left shr 20} MB left"
    val subMonthly get() = t("اشتراک ماهانه", "Monthly plan")
    val subYearly get() = t("اشتراک سالانه", "Yearly plan")
    val subMonthlyDesc get() = t("هر ماه تمدید می‌شود. بدون محدودیت حجم.", "Renews every month. No data limit.")
    val subYearlyDesc get() = t("به‌صرفه‌تر از ماهانه. بدون محدودیت حجم.", "Better value than monthly. No data limit.")
    val subBuy get() = t("خرید از کافه‌بازار", "Buy via Cafe Bazaar")
    val subPriceNote get() = t("قیمت و تمدید در صفحه‌ی پرداخت کافه‌بازار نمایش داده می‌شود.", "Price and renewal are shown on Cafe Bazaar's payment page.")
    val subRefresh get() = t("بازخوانی وضعیت", "Refresh status")
    val subFail get() = t("خرید انجام نشد", "Purchase failed")
    val subNoBazaar get() = t("کافه‌بازار را نصب یا به‌روز کنید و وارد حساب بازار شوید", "Install or update Cafe Bazaar and sign in")
    val subWindowsFree get() = t("نسخه‌ی ویندوز فعلاً رایگان است.", "The Windows version is free for now.")
    val monTitle get() = t("پایش مصرف", "Usage monitor")
    val monMenuDesc get() = t("ببینید اینترنت اشتراکی صرف چه کاری می‌شود", "See what the shared internet is used for")
    val monIntro get() = t("این صفحه نشان می‌دهد در این نشست چه نوع دیتایی رد شده تا بدانید اتصال به درد کارتان می‌خورد یا نه. تخمین است: فقط نام سایت، اندازه و سرعت اتصال بررسی می‌شود و محتوا هرگز خوانده یا ذخیره نمی‌شود.", "This page shows what kind of data went through in this session, so you can judge whether the connection suits you. It is an estimate: only the site name, size and speed of connections are looked at; content is never read or stored.")
    val monEmpty get() = t("هنوز دیتایی رد نشده. اشتراک را شروع کنید و یک دستگاه وصل شود.", "No data yet. Start sharing and connect a device.")
    val monTotal get() = t("مجموع", "Total")
    val monPeak get() = t("بیشترین سرعت دریافت", "Peak download speed")
    val monByKind get() = t("بر اساس نوع مصرف", "By kind of use")
    val monByDevice get() = t("بر اساس دستگاه", "By device")
    val monTopSites get() = t("پرمصرف‌ترین سایت‌ها", "Top sites")
    val monVerdict get() = t("نتیجه", "Verdict")
    fun catName(c: ir.mrpc.hotshare.host.Cat) = when (c) {
        ir.mrpc.hotshare.host.Cat.WEB -> t("صفحه‌های وب", "Web pages")
        ir.mrpc.hotshare.host.Cat.IMAGE -> t("عکس", "Images")
        ir.mrpc.hotshare.host.Cat.VIDEO -> t("فیلم و ویدیو", "Video")
        ir.mrpc.hotshare.host.Cat.DOWNLOAD -> t("دانلود فایل", "File downloads")
        ir.mrpc.hotshare.host.Cat.SOCIAL -> t("شبکه‌های اجتماعی", "Social media")
        ir.mrpc.hotshare.host.Cat.CHAT -> t("پیام‌رسان و تماس", "Chat and calls")
        ir.mrpc.hotshare.host.Cat.OTHER -> t("سایر", "Other")
    }
    fun monVerdictText(peakBps: Long, bulkShare: Int, hasData: Boolean): String = when {
        !hasData -> monEmpty
        peakBps >= 2_000_000 -> t("سرعت عالی است؛ برای ویدیو و دانلود سنگین مناسب است.", "Excellent speed; fine for video and heavy downloads.")
        peakBps >= 600_000 -> t("سرعت خوب است؛ برای وب، عکس و ویدیوی معمولی مناسب است.", "Good speed; fine for browsing, pictures and normal video.")
        peakBps >= 150_000 -> t("سرعت متوسط است؛ برای وب و پیام‌رسان خوب است، ویدیو ممکن است کیفیت پایین بیاید.", "Average speed; good for browsing and chat, video may drop in quality.")
        else -> t("سرعت پایین است؛ فقط برای پیام‌رسان و صفحه‌های سبک مناسب است.", "Low speed; only suitable for chat and light pages.")
    } + if (hasData && bulkShare >= 60) t(" بیشتر مصرف شما ویدیو/دانلود است و حجم را سریع تمام می‌کند.", " Most of your use is video/downloads, which burns data fast.") else ""

    // ───────── ways to connect (Wi-Fi / Bluetooth / hotspot / cable) ─────────
    val linksTitle get() = t("راه‌های اتصال (به ترتیب اولویت)", "Ways to connect (best first)")
    val linksHint get() = t(
        "برنامه خودش بهترین راهِ ممکن را انتخاب می‌کند و اگر یکی نشد سراغ بعدی می‌رود. لازم نیست چیزی را دستی انتخاب کنی.",
        "The app picks the best possible way by itself and moves on to the next if one fails. Nothing to choose by hand."
    )
    val linkBest get() = t("بهترین الان", "Best now")
    val linkWifiName get() = t("۱. همان وای‌فای", "1. Same Wi-Fi")
    val linkWifiOn get() = t("این گوشی به وای‌فای وصل است. اگر گوشی دوم هم به همین وای‌فای وصل باشد، سریع‌ترین راه است و هات‌اسپات لازم نیست.", "This phone is on Wi-Fi. If the other phone is on the same Wi-Fi it is the fastest way and no hotspot is needed.")
    val linkWifiOff get() = t("این گوشی به وای‌فای وصل نیست.", "This phone is not on Wi-Fi.")
    val linkBtName get() = t("۲. بلوتوث", "2. Bluetooth")
    val linkBtOn get() = t("آماده است. بدون وای‌فای و هات‌اسپات کار می‌کند و وای‌فای دو گوشی دست‌نخورده می‌ماند. کندتر از وای‌فای است؛ برای پیام‌رسان و وب خوب است.", "Ready. Works without Wi-Fi or hotspot and leaves both phones' Wi-Fi alone. Slower than Wi-Fi; fine for chat and browsing.")
    val linkBtOff get() = t("بلوتوث خاموش است یا اجازه داده نشده.", "Bluetooth is off or not allowed.")
    val linkBtNo get() = t("این گوشی اتصال داده با بلوتوث ندارد (اندروید ۱۰ یا بالاتر لازم است). فقط برای پیدا کردن دستگاه‌ها استفاده می‌شود.", "This phone cannot carry data over Bluetooth (needs Android 10+). Bluetooth is used only to find devices.")
    val linkHotspotName get() = t("۳. هات‌اسپات", "3. Hotspot")
    val linkHotspotOn get() = t("روشن است؛ گوشی دوم نام و رمز را خودکار می‌گیرد و وصل می‌شود.", "On; the other phone gets the name and password by itself and joins.")
    val linkHotspotAuto get() = t("اگر وای‌فای نباشد، برنامه خودش هات‌اسپات می‌سازد و نام و رمز را به گوشی دوم می‌دهد.", "With no Wi-Fi the app makes a hotspot by itself and hands its name and password to the other phone.")
    val linkHotspotOff get() = t("خاموش است. فقط وقتی لازم می‌شود که وای‌فای و بلوتوث جواب ندهند.", "Off. Only needed when Wi-Fi and Bluetooth do not work.")
    val makeHotspot get() = t("ساخت هات‌اسپات", "Make hotspot")
    val linkUsbName get() = t("۴. کابل", "4. Cable")
    val linkUsbOn get() = t("کابل شناسایی شد.", "Cable detected.")
    val linkUsbOff get() = t("گوشی را با کابل به گوشی یا کامپیوتر وصل کن و «اشتراک اینترنت با یو‌اس‌بی» را روشن کن.", "Plug the phone into a phone or computer and turn on USB tethering.")
    val stageBt get() = t("اتصال بلوتوث", "Bluetooth link")
    val errBtLost get() = t("اتصال بلوتوث قطع شد. دو گوشی را نزدیک هم بگذار و دوباره امتحان کن.", "The Bluetooth link was lost. Keep the phones close and try again.")
    fun linkName(k: ir.mrpc.hotshare.client.LinkKind) = when (k) {
        ir.mrpc.hotshare.client.LinkKind.WIFI -> t("همان وای‌فای", "the same Wi-Fi")
        ir.mrpc.hotshare.client.LinkKind.BLUETOOTH -> t("بلوتوث", "Bluetooth")
        ir.mrpc.hotshare.client.LinkKind.HOTSPOT -> t("هات‌اسپات", "hotspot")
        ir.mrpc.hotshare.client.LinkKind.USB -> t("کابل", "cable")
    }
    fun viaLink(k: ir.mrpc.hotshare.client.LinkKind) = t("راه اتصال: ${linkName(k)}", "Linked through: ${linkName(k)}")
    fun whyText(w: ir.mrpc.hotshare.client.Why) = when (w) {
        ir.mrpc.hotshare.client.Why.VPN_PERMISSION -> t("اجازه‌ی اتصال امن داده نشد یا پس گرفته شد.", "The secure-connection permission was not given or was withdrawn.")
        ir.mrpc.hotshare.client.Why.ENGINE_LOAD -> t("موتور تونل روی این گوشی بارگذاری نشد (نسخه‌ی برنامه با پردازنده‌ی گوشی سازگار نیست).", "The tunnel engine could not be loaded on this phone (build does not match its processor).")
        ir.mrpc.hotshare.client.Why.ENGINE_START -> t("موتور تونل شروع نشد.", "The tunnel engine did not start.")
        ir.mrpc.hotshare.client.Why.ENGINE_STOPPED -> t("موتور تونل بلافاصله بعد از شروع متوقف شد.", "The tunnel engine stopped right after starting.")
        ir.mrpc.hotshare.client.Why.NO_ANSWER -> t("موتور تونل در ۲۵ ثانیه جواب نداد.", "The tunnel engine did not answer within 25 seconds.")
        ir.mrpc.hotshare.client.Why.LICENSE -> t("شروع رد شد: دوره‌ی آزمایشی تمام شده یا اشتراک از بازار تأیید نشده است.", "Start refused: the trial is over or the subscription is not confirmed by Bazaar.")
        ir.mrpc.hotshare.client.Why.BT_LOST -> t("اتصال بلوتوث به میزبان قطع شد.", "The Bluetooth link to the host was lost.")
        ir.mrpc.hotshare.client.Why.UNEXPECTED -> t("خطای غیرمنتظره؛ گزارش عیب‌یابی را از منو بفرست.", "Unexpected error; send the diagnostic report from the menu.")
    }
    val onBt get() = t("بلوتوث", "Bluetooth")
    val onBtWifi get() = t("بلوتوث و وای‌فای", "Bluetooth and Wi-Fi")

    // ───────── what to share: connection + internet, or the secure connection only ─────────
    val scopeTitle get() = t("چه چیزی شیر شود؟", "What should be shared?")
    val scopeBoth get() = t("اینترنت و اتصال امن با هم", "Internet and secure connection together")
    val scopeBothDesc get() = t("هر چیزی که این گوشی الان استفاده می‌کند شیر می‌شود؛ حتی اگر اتصال امن خاموش باشد.", "Whatever this phone is using right now is shared, even if the secure connection is off.")
    val scopeVpn get() = t("فقط اتصال امن", "Secure connection only")
    val scopeVpnDesc get() = t("فقط وقتی اتصال امن این گوشی روشن است شیر می‌شود. اگر اتصال امن قطع شود، شیر هم قطع می‌شود تا اینترنت معمولی تو از آن بیرون نرود.", "Shared only while this phone's secure connection is on. If it drops, sharing stops too, so your plain internet never leaks out.")
    val scopeDontAsk get() = t("دفعه بعد نپرس", "Don't ask next time")
    val scopeVpnWaiting get() = t("حالت «فقط اتصال امن» روشن است ولی اتصال امن این گوشی خاموش است؛ تا روشن نشود چیزی شیر نمی‌شود.", "\"Secure connection only\" is on but this phone's secure connection is off; nothing is shared until it is on.")
    val scopeNow get() = t("درحال اشتراک: ", "Sharing: ")
}
