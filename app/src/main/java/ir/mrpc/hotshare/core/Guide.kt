package ir.mrpc.hotshare.core

/** The one guide of the app: every sentence appears once. A picture is assets/guide/<name>-<lang>.webp. */
object Guide {
    class Step(val title: String, val text: String, val picture: String)

    fun steps(fa: Boolean): List<List<Step>> = if (fa) listOf(
        listOf(
            Step("فرستنده: اتصال امن و اشتراک", "اتصال امن گوشی را روشن کنید، «اشتراک اینترنت امن» و بعد «شروع اشتراک» را بزنید.", "ph-home"),
            Step("گیرنده: جستجو", "«دریافت اینترنت امن» را بزنید و روی نام فرستنده در رادار بزنید.", "ph-radar"),
            Step("اگر پیدا نشد", "کیوآر فرستنده را اسکن کنید یا کد آن را وارد کنید.", "ph-share")
        ),
        listOf(
            Step("گوشی: اشتراک", "اتصال امن را روشن و اشتراک را شروع کنید.", "ph-share"),
            Step("کامپیوتر: دریافت", "کامپیوتر را به وای‌فای یا هات‌اسپات گوشی وصل کنید، در برنامه‌ی کامپیوتر «دریافت» را باز کنید و گوشی را انتخاب کنید.", "pc-receive")
        ),
        listOf(
            Step("کامپیوتر: اشتراک", "اتصال امن کامپیوتر را روشن کنید و در «اشتراک» دکمه‌ی «شروع اشتراک» را بزنید.", "pc-share"),
            Step("گوشی: دریافت", "«دریافت اینترنت امن» را بزنید و کامپیوتر را در رادار انتخاب کنید، یا کیوآر را اسکن کنید.", "ph-radar"),
            Step("تأیید", "روی کامپیوتر «اجازه» را بزنید.", "pc-devices")
        ),
        listOf(
            Step("کامپیوتر اول: اشتراک", "اتصال امن را روشن و اشتراک را شروع کنید.", "pc-share"),
            Step("کامپیوتر دوم: دریافت", "در «دریافت» کامپیوتر اول را انتخاب و کد را وارد کنید.", "pc-receive"),
            Step("تأیید", "روی کامپیوتر اول «اجازه» را بزنید.", "pc-devices")
        )
    ) else listOf(
        listOf(
            Step("Sender: secure connection and share", "Turn on the phone's secure connection, tap “Share secure internet”, then “Start sharing”.", "ph-home"),
            Step("Receiver: search", "Tap “Receive secure internet” and tap the sender's name on the radar.", "ph-radar"),
            Step("Not found?", "Scan the sender's QR or type its code.", "ph-share")
        ),
        listOf(
            Step("Phone: share", "Turn the secure connection on and start sharing.", "ph-share"),
            Step("Computer: receive", "Join the phone's Wi-Fi or hotspot, open “Receive” in the computer app and pick the phone.", "pc-receive")
        ),
        listOf(
            Step("Computer: share", "Turn the computer's secure connection on and press “Start sharing”.", "pc-share"),
            Step("Phone: receive", "Tap “Receive secure internet” and pick the computer on the radar, or scan the QR.", "ph-radar"),
            Step("Approve", "Press “Allow” on the computer.", "pc-devices")
        ),
        listOf(
            Step("First computer: share", "Turn the secure connection on and start sharing.", "pc-share"),
            Step("Second computer: receive", "Under “Receive” pick the first computer and type its code.", "pc-receive"),
            Step("Approve", "Press “Allow” on the first computer.", "pc-devices")
        )
    )

    /** Errors and installation problems only; how-to lives in the steps above. */
    fun problems(fa: Boolean): List<Pair<String, String>> = if (fa) listOf(
        "دکمه‌ی اشتراک یا دریافت خاکستری است" to "هر دستگاه در یک لحظه فقط یکی از این دو کار را می‌کند. اولی را متوقف کنید تا دومی باز شود.",
        "دستگاه پیدا نمی‌شود" to "هر دو در یک شبکه باشند. بعضی مودم‌ها دستگاه‌ها را از هم جدا می‌کنند؛ از هات‌اسپات استفاده کنید.",
        "وصل است ولی سایت باز نمی‌شود" to "اتصال امن دستگاه فرستنده را روی خودش آزمایش کنید. «دی‌ان‌اس خصوصی» گوشی گیرنده را خاموش کنید.",
        "اتصال بعد از مدتی قطع می‌شود" to "در تنظیمات گوشی، محدودیت باتری این برنامه را بردارید.",
        "نصب روی گوشی متوقف می‌شود" to "اجازه‌ی «نصب برنامه‌های ناشناس» را به برنامه‌ای که فایل را باز کرده بدهید.",
        "ویندوز هنگام نصب هشدار می‌دهد" to "فایل امضای دیجیتال پولی ندارد. «اطلاعات بیشتر» و بعد «اجرا» را بزنید."
    ) else listOf(
        "The share or receive button is grey" to "A device does only one of the two at a time. Stop the first to unlock the second.",
        "The device is not found" to "Both must be on one network. Some routers isolate devices; use a hotspot.",
        "Connected but sites don't open" to "Test the secure connection on the sharing device itself. Turn off “Private DNS” on the receiving phone.",
        "The connection drops after a while" to "Remove the battery restriction for this app in the phone settings.",
        "Installing on the phone is blocked" to "Allow “Install unknown apps” for the app that opened the file.",
        "Windows warns during install" to "The file has no paid signature. Choose “More info”, then “Run anyway”."
    )
}
