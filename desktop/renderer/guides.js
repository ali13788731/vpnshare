// راهنمای مرحله‌به‌مرحله — هر سناریو یک صفحه‌ی جدا با قالب ثابت: «چه لازم است» ← «مراحل» ← «اگر کار نکرد».
// گروه‌ها ترتیب نمایش در صفحه‌ی راهنما را تعیین می‌کنند.
window.HS_GUIDE_GROUPS = {
  fa: { start: 'شروع', pc: 'کامپیوتر و کامپیوتر', phone: 'گوشی و کامپیوتر', pages: 'آموزش صفحه‌ها', fix: 'مشکل دارم' },
  en: { start: 'Start', pc: 'Computer ↔ computer', phone: 'Phone ↔ computer', pages: 'Page guides', fix: 'Troubleshooting' }
};

window.HS_GUIDES = [
  /* ───── شروع ───── */
  {
    id: 'which', group: 'start', icon: 'help', go: null,
    fa: {
      title: 'کدام را انتخاب کنم؟', desc: 'دادن VPN یا گرفتن VPN',
      intro: 'هر دستگاه در هر لحظه فقط یکی از این دو کار را می‌کند.',
      need: ['«میزبان» دستگاهی است که VPN روشن دارد و آن را می‌دهد.', '«گیرنده» دستگاهی است که VPN ندارد و از میزبان می‌گیرد.'],
      steps: ['اگر روی این کامپیوتر VPN روشن است و می‌خواهی دیگری استفاده کند: «اشتراک VPN» (خانه ← اشتراک).', 'اگر VPN ندارد و می‌خواهی از دستگاه دیگر بگیری: «دریافت VPN» (خانه ← دریافت).', 'سپس راهنمای مناسب حالت خودت را از همین صفحه‌ی راهنما باز کن (کامپیوتر به کامپیوتر، کابل، یا گوشی).'],
      fail: ['نمی‌شود هم‌زمان هم VPN داد هم گرفت؛ اول یکی را قطع کن.']
    },
    en: {
      title: 'Which one should I pick?', desc: 'Share a VPN or get one',
      intro: 'A device does only one of these at a time.',
      need: ['The “host” has a VPN running and gives it away.', 'The “receiver” has no VPN and takes it from the host.'],
      steps: ['If this computer has a VPN on and you want another device to use it: “Share VPN” (Home → Share).', 'If you have no VPN and want one from another device: “Get VPN” (Home → Get).', 'Then open the guide for your setup from this page (computer to computer, cable, or phone).'],
      fail: ['You cannot share and receive at the same time; stop one first.']
    }
  },
  {
    id: 'basics', group: 'start', icon: 'keyboard', go: null,
    fa: {
      title: 'کد، QR و لینک چه فرقی دارند؟', desc: 'سه راه وصل شدن به میزبان',
      intro: 'هر سه یک کار می‌کنند؛ فقط راحتی‌شان فرق دارد.',
      need: ['میزبان «اشتراک VPN» را شروع کرده باشد.'],
      steps: ['کد ۸ رقمی: ساده‌ترین راه. فقط عدد را در گیرنده بزن؛ گیرنده خودش میزبان را پیدا می‌کند.', 'QR: روی گوشی بزن «اسکن QR» و صفحه‌ی میزبان را نشان بده. اگر نام و رمز هات‌اسپات در QR باشد خودکار وصل می‌شود.', 'لینک (hotshare://…): برای وقتی که میزبان دور است؛ لینک را کپی کن، بفرست و در گیرنده «چسباندن لینک» را بزن.'],
      fail: ['QR نمی‌خواند: نور را بیشتر کن یا کد را تایپ کن.', 'کد قبول نشد: ۵ بار اشتباه = یک دقیقه بلاک. صبر کن و درست بزن.']
    },
    en: {
      title: 'Code, QR or link?', desc: 'Three ways to reach the host',
      intro: 'All three do the same thing; they only differ in convenience.',
      need: ['The host has pressed “Share VPN”.'],
      steps: ['8-digit code: the easiest. Type it on the receiver; it finds the host by itself.', 'QR: on a phone press “Scan QR” and point it at the host screen. If the hotspot name and password are inside, it joins automatically.', 'Link (hotshare://…): for a far-away host; copy it, send it and press “Paste link” on the receiver.'],
      fail: ['QR won’t scan: add light, or type the code.', 'Code rejected: 5 wrong tries = 1 minute block. Wait and retype.']
    }
  },

  /* ───── کامپیوتر و کامپیوتر ───── */
  {
    id: 'pc-lan', group: 'pc', icon: 'computer', go: 'host', goLabel: { fa: 'شروع اشتراک', en: 'Start sharing' },
    fa: {
      title: 'کامپیوتر به کامپیوتر با مودم یا وای‌فای', desc: 'هر دو روی یک شبکه',
      intro: 'کامپیوتر A (دارای VPN) VPN را به کامپیوتر B می‌دهد.',
      need: ['هر دو کامپیوتر به یک مودم یا یک وای‌فای وصل باشند (کابل یا بی‌سیم، فرقی ندارد).', 'روی A یک VPN روشن باشد.', 'برنامه روی هر دو نصب باشد.'],
      steps: ['روی A: خانه ← «اشتراک VPN» ← «شروع اشتراک». کد ۸ رقمی را ببین.', 'ویندوز: یک‌بار در تب «اتصال» دکمه‌ی «باز کردن فایروال» را بزن (باید برنامه با دسترسی مدیر اجرا شده باشد).', 'روی B: خانه ← «دریافت VPN» ← «وارد کردن کد» ← کد A را بزن ← «اتصال».', 'منتظر بمان تا «متصل شد» بیاید. مرورگر B حالا از VPN A می‌رود. برای تست در یک سایت «my ip» آی‌پی را ببین.'],
      fail: ['پیدا نشد: فایروال A را باز کن، و مطمئن شو هر دو روی یک شبکه‌اند (بعضی وای‌فای‌ها دستگاه‌ها را از هم جدا می‌کنند).', 'باز هم پیدا نشد: در پنجره‌ی کد، «آدرس میزبان» را باز کن و آی‌پی A را که در تب «اتصال» A نوشته شده بزن.', 'بعضی برنامه‌ها پراکسی سیستم را نمی‌خوانند؛ در آن‌ها پراکسی را روی 127.0.0.1 و پورت نمایش‌داده‌شده بگذار.']
    },
    en: {
      title: 'Computer to computer over a router or Wi-Fi', desc: 'Both on the same network',
      intro: 'Computer A (with the VPN) gives it to computer B.',
      need: ['Both computers on the same router or Wi-Fi (wired or wireless).', 'A VPN running on A.', 'The app installed on both.'],
      steps: ['On A: Home → “Share VPN” → “Start sharing”. Note the 8-digit code.', 'Windows: once, press “Open firewall” in the Connect tab (run the app as administrator).', 'On B: Home → “Get VPN” → “Enter code” → type A’s code → “Connect”.', 'Wait for “Connected”. B’s browser now uses A’s VPN. Check a “my ip” site to confirm.'],
      fail: ['Not found: open A’s firewall and make sure both are on the same network (some Wi-Fi isolates devices).', 'Still not found: in the code window open “Host address” and type A’s IP shown in A’s Connect tab.', 'Some apps ignore the system proxy; set them to 127.0.0.1 and the port shown on the connected screen.']
    }
  },
  {
    id: 'pc-cable', group: 'pc', icon: 'link', go: 'host', goLabel: { fa: 'شروع اشتراک', en: 'Start sharing' },
    fa: {
      title: 'کابل شبکه مستقیم بین دو کامپیوتر', desc: 'بدون مودم و بدون وای‌فای',
      intro: 'وقتی مودم یا وای‌فای نیست، یک کابل اترنت دو کامپیوتر را مستقیم وصل می‌کند.',
      need: ['یک کابل اترنت (LAN) و پورت شبکه روی هر دو کامپیوتر (برای لپ‌تاپ‌های بدون پورت: مبدل USB به اترنت).', 'روی A یک VPN روشن باشد.'],
      steps: ['کابل را بین دو کامپیوتر وصل کن.', 'ویندوز و مک: حدود یک دقیقه صبر کن تا هر دو آدرس 169.254.x.x بگیرند.', 'لینوکس: تنظیمات شبکه ← همان کابل ← IPv4 ← روش «Link-Local Only» ← ذخیره و دوباره وصل کن.', 'روی A: «اشتراک VPN» ← «شروع اشتراک». در تب «اتصال» باید یک آدرس با برچسب «کابل مستقیم» دیده شود.', 'روی B: «دریافت VPN» ← کد را بزن ← «اتصال».'],
      fail: ['آدرس «کابل مستقیم» دیده نمی‌شود: کمی صبر کن، کابل را دوباره بزن، و مطمئن شو وای‌فای همان کارت نیست.', 'پیدا نشد: فایروال ویندوز A را باز کن (دکمه‌ی «باز کردن فایروال»).', 'اگر A هم‌زمان به اینترنت دیگری وصل است مشکلی نیست؛ برنامه همه‌ی کارت‌ها را امتحان می‌کند.']
    },
    en: {
      title: 'Direct Ethernet cable between two computers', desc: 'No router, no Wi-Fi',
      intro: 'With no router or Wi-Fi, one Ethernet cable links the two computers directly.',
      need: ['An Ethernet cable and a LAN port on both (USB-to-Ethernet adapter if missing).', 'A VPN running on A.'],
      steps: ['Plug the cable between the two computers.', 'Windows and macOS: wait about a minute for both to get 169.254.x.x addresses.', 'Linux: Network settings → that cable → IPv4 → method “Link-Local Only” → save and reconnect.', 'On A: “Share VPN” → “Start sharing”. The Connect tab should list an address labelled “Direct cable”.', 'On B: “Get VPN” → type the code → “Connect”.'],
      fail: ['No “Direct cable” address: wait a bit, replug the cable, and make sure it is not the Wi-Fi card.', 'Not found: open A’s Windows firewall (“Open firewall” button).', 'It is fine if A is also on another internet connection; the app tries every card.']
    }
  },

  /* ───── گوشی و کامپیوتر ───── */
  {
    id: 'phone-wifi', group: 'phone', icon: 'phone', go: 'receive', goLabel: { fa: 'دریافت VPN', en: 'Get VPN' },
    fa: {
      title: 'VPN گوشی ← کامپیوتر با وای‌فای', desc: 'هات‌اسپات گوشی یا وای‌فای مشترک',
      intro: 'گوشی VPN دارد و کامپیوتر از آن استفاده می‌کند.',
      need: ['برنامه‌ی HotShare روی گوشی و کامپیوتر.', 'VPN روی گوشی روشن باشد.', 'هات‌اسپات گوشی روشن باشد، یا هر دو به یک وای‌فای وصل باشند.'],
      steps: ['گوشی: VPN را روشن کن ← HotShare ← «اشتراک VPN» ← «شروع».', 'هات‌اسپات گوشی را روشن کن (یا کامپیوتر را به همان وای‌فای وصل کن).', 'کامپیوتر: «دریافت VPN» ← کد ۸ رقمی گوشی ← «اتصال». اگر به هات‌اسپات وصل نیستی، برنامه نام و رمز را نشان می‌دهد.', 'وقتی «متصل شد» آمد، مرورگر کامپیوتر از VPN گوشی می‌رود.'],
      fail: ['«میزبان پیدا نشد»: مطمئن شو گوشی «شروع اشتراک» را زده و VPN روشن است.', 'همزمان نمی‌شود روی کامپیوتر VPN دیگری هم روشن باشد.']
    },
    en: {
      title: 'Phone VPN → computer over Wi-Fi', desc: 'Phone hotspot or shared Wi-Fi',
      intro: 'The phone has the VPN and the computer uses it.',
      need: ['HotShare on the phone and the computer.', 'VPN on in the phone.', 'The phone’s hotspot on, or both on the same Wi-Fi.'],
      steps: ['Phone: turn the VPN on → HotShare → “Share VPN” → “Start”.', 'Turn on the phone’s hotspot (or join the same Wi-Fi with the computer).', 'Computer: “Get VPN” → the phone’s 8-digit code → “Connect”. If you are not on the hotspot the app shows its name and password.', 'When “Connected” appears, the computer’s browser uses the phone’s VPN.'],
      fail: ['“Host not found”: make sure the phone pressed “Start sharing” and its VPN is on.', 'No other VPN may be running on the computer at the same time.']
    }
  },
  {
    id: 'usb-p2c', group: 'phone', icon: 'tether', go: 'receive', goLabel: { fa: 'دریافت VPN', en: 'Get VPN' },
    fa: {
      title: 'VPN گوشی ← کامپیوتر با کابل USB', desc: 'بدون وای‌فای، با USB tethering',
      intro: 'کابل USB گوشی را به شبکه‌ی کامپیوتر تبدیل می‌کند و VPN گوشی از آن می‌گذرد.',
      need: ['کابل USB داده (فقط‌شارژ کار نمی‌کند).', 'VPN روشن روی گوشی و HotShare روی هر دو.'],
      steps: ['گوشی را با کابل به کامپیوتر وصل کن.', 'گوشی: تنظیمات ← اتصال/هات‌اسپات ← «USB tethering» (اشتراک اینترنت USB) را روشن کن.', 'گوشی: VPN روشن ← HotShare ← «اشتراک VPN» ← «شروع». (روی اندروید آدرس USB خودکار شناخته می‌شود.)', 'کامپیوتر: «دریافت VPN» ← کد گوشی ← «اتصال». کامپیوتر گوشی را از روی کابل پیدا می‌کند.'],
      fail: ['گزینه‌ی USB tethering خاکستری است: کابل داده‌ی دیگر امتحان کن و روی گوشی «انتقال فایل» را انتخاب کن.', 'ویندوز درایور نمی‌شناسد: درایور «Remote NDIS» یا آپدیت ویندوز لازم است.', 'پیدا نشد: در پنجره‌ی کد آدرس 192.168.42.129 (آدرس معمول گوشی) را در «آدرس میزبان» بزن.']
    },
    en: {
      title: 'Phone VPN → computer over a USB cable', desc: 'No Wi-Fi, using USB tethering',
      intro: 'The USB cable becomes a network between phone and computer, and the phone’s VPN rides on it.',
      need: ['A USB data cable (charge-only cables do not work).', 'A VPN on the phone and HotShare on both.'],
      steps: ['Plug the phone into the computer.', 'Phone: Settings → Connections/Hotspot → turn on “USB tethering”.', 'Phone: VPN on → HotShare → “Share VPN” → “Start”. (On Android the USB address is detected automatically.)', 'Computer: “Get VPN” → the phone’s code → “Connect”. The computer finds the phone over the cable.'],
      fail: ['USB tethering is greyed out: try another data cable and pick “File transfer” on the phone.', 'Windows lacks the driver: install the “Remote NDIS” driver or update Windows.', 'Not found: in the code window type 192.168.42.129 (the usual phone address) under “Host address”.']
    }
  },
  {
    id: 'usb-c2p', group: 'phone', icon: 'download', go: 'host', goLabel: { fa: 'شروع اشتراک', en: 'Start sharing' },
    fa: {
      title: 'VPN کامپیوتر ← گوشی با کابل USB', desc: 'گوشی از VPN کامپیوتر استفاده می‌کند',
      intro: 'کامپیوتر VPN دارد؛ گوشی از طریق همان کابل آن را می‌گیرد.',
      need: ['کابل USB داده، VPN روشن روی کامپیوتر، HotShare روی هر دو.'],
      steps: ['گوشی را با کابل به کامپیوتر وصل کن و «USB tethering» را روی گوشی روشن کن.', 'کامپیوتر: «اشتراک VPN» ← «شروع اشتراک». در تب «اتصال» آدرسی با برچسب «USB (گوشی)» دیده می‌شود.', 'گوشی: HotShare ← «دریافت VPN» ← حالت «کامپیوتر» ← کد ۸ رقمی ← «اتصال».', 'گوشی کامپیوتر را روی کابل پیدا می‌کند و ترافیکش از VPN کامپیوتر می‌رود.'],
      fail: ['پیدا نشد: فایروال ویندوز کامپیوتر را باز کن، و در گوشی آدرس کامپیوتر (از تب «اتصال») را در «آدرس کامپیوتر» بزن.', 'روی گوشی هم‌زمان VPN دیگری روشن نباشد.']
    },
    en: {
      title: 'Computer VPN → phone over a USB cable', desc: 'The phone uses the computer’s VPN',
      intro: 'The computer has the VPN; the phone takes it over the same cable.',
      need: ['A USB data cable, a VPN on the computer, HotShare on both.'],
      steps: ['Plug the phone in and turn on “USB tethering” on the phone.', 'Computer: “Share VPN” → “Start sharing”. The Connect tab shows an address labelled “USB (phone)”.', 'Phone: HotShare → “Get VPN” → “Computer” mode → 8-digit code → “Connect”.', 'The phone finds the computer over the cable and its traffic goes through the computer’s VPN.'],
      fail: ['Not found: open the computer’s Windows firewall and type the computer’s address (from the Connect tab) under “Computer address” on the phone.', 'No other VPN may be running on the phone.']
    }
  },

  /* ───── آموزش صفحه‌ها ───── */
  {
    id: 'page-share', group: 'pages', icon: 'share', go: 'host', goLabel: { fa: 'باز کردن اشتراک', en: 'Open Share' },
    fa: {
      title: 'صفحه‌ی اشتراک VPN', desc: 'سه تب: وضعیت، اتصال، دستگاه‌ها',
      intro: 'این صفحه سه تب دارد؛ هر کدام کار جدایی می‌کند.',
      need: [],
      steps: ['وضعیت: نشان می‌دهد شبکه و VPN روشن‌اند یا نه. هر دو باید سبز باشند.', 'اتصال: کد ۸ رقمی، QR، لینک، فهرست آدرس‌های این کامپیوتر، فایروال و راهنمای کابل. گیرنده از اینجا وصل می‌شود.', 'دستگاه‌ها: نام هر دستگاه متصل، مدت اتصال و حجم مصرف.', 'تأیید: وقتی دستگاه جدید می‌آید یک پنجره می‌پرسد: «همیشه مجاز»، «فقط این بار» یا «رد».', 'دکمه‌ی پایین «شروع/توقف اشتراک» است. «کد جدید» کد را عوض می‌کند و دستگاه‌های قبلی قطع می‌شوند.'],
      fail: ['«پورت پر است»: «کد جدید» را بزن.', 'VPN قرمز است: VPN را روشن کن یا در منو ← تنظیمات اشتراک «پراکسی بالادستی» را بده.']
    },
    en: {
      title: 'The Share VPN page', desc: 'Three tabs: Status, Connect, Devices',
      intro: 'This page has three tabs; each does one job.',
      need: [],
      steps: ['Status: shows whether network and VPN are on. Both should be green.', 'Connect: the 8-digit code, QR, link, this computer’s addresses, firewall and the cable guide. Receivers connect from here.', 'Devices: each connected device, how long and how much data.', 'Approval: when a new device arrives a window asks “Always allow”, “Just this time” or “Deny”.', 'The bottom button is “Start/Stop sharing”. “New code” changes the code and disconnects earlier devices.'],
      fail: ['“Port busy”: press “New code”.', 'VPN is red: turn the VPN on, or set an “upstream proxy” in Menu → Sharing settings.']
    }
  },
  {
    id: 'page-receive', group: 'pages', icon: 'scan', go: 'receive', goLabel: { fa: 'باز کردن دریافت', en: 'Open Get' },
    fa: {
      title: 'صفحه‌ی دریافت VPN', desc: 'کد، QR، لینک و اتصال',
      intro: 'در این صفحه به میزبان وصل می‌شوی.',
      need: ['میزبان «شروع اشتراک» را زده باشد.'],
      steps: ['وارد کردن کد: ۸ رقم را بزن. «آدرس میزبان» (اختیاری) فقط وقتی لازم است که پیدا نشود.', 'اسکن QR: با وب‌کم یا از روی عکس.', 'چسباندن لینک: لینک hotshare:// را بچسبان.', 'در صفحه‌ی اتصال سه مرحله می‌بینی: شبکه ← بررسی میزبان ← تونل. هر مرحله وقتی انجام شد تیک می‌خورد.', 'بعد از اتصال، «پراکسی سیستم» خودکار تنظیم می‌شود و با «قطع اتصال» برمی‌گردد.'],
      fail: ['«رمز اشتباه»: کد را دوباره از میزبان بگیر (ممکن است عوض شده باشد).', 'برنامه‌ای از VPN رد نمی‌شود: پراکسی آن را روی 127.0.0.1 و پورت نمایش‌داده‌شده بگذار.']
    },
    en: {
      title: 'The Get VPN page', desc: 'Code, QR, link and connecting',
      intro: 'This is where you connect to a host.',
      need: ['The host has pressed “Start sharing”.'],
      steps: ['Enter code: type the 8 digits. “Host address” (optional) is only needed if it is not found.', 'Scan QR: with a webcam or from an image.', 'Paste link: paste the hotshare:// link.', 'The connect screen shows three stages: Network → Check host → Tunnel. Each is ticked when done.', 'After connecting, the “system proxy” is set automatically and restored on “Disconnect”.'],
      fail: ['“Wrong code”: get the code again from the host (it may have changed).', 'An app does not use the VPN: set its proxy to 127.0.0.1 and the port shown.']
    }
  },
  {
    id: 'upstream', group: 'pages', icon: 'link', go: null,
    fa: {
      title: 'VPN از نوع پراکسی (v2rayN، Clash)', desc: 'وقتی VPN کارت شبکه نمی‌سازد',
      intro: 'بعضی VPNها فقط پراکسی محلی می‌دهند. برای دادن آن‌ها باید آدرس پراکسی را به برنامه بدهی.',
      need: ['آدرس و پورت پراکسی VPN (مثلاً 127.0.0.1 و 10808).'],
      steps: ['منو ← تنظیمات اشتراک ← «پراکسی بالادستی» را روشن کن.', 'نوع (SOCKS5 یا HTTP)، آدرس و پورت را بزن.', 'اگر پراکسی سیستم از قبل روشن باشد، برنامه خودش پیشنهاد می‌دهد «استفاده از آن».', 'اشتراک را شروع کن. در تب «وضعیت» باید «VPN از طریق پراکسی روشن است» ببینی.'],
      fail: ['با پراکسی بالادستی UDP (مثل QUIC) رد نمی‌شود؛ برنامه‌ها خودکار به TCP برمی‌گردند.']
    },
    en: {
      title: 'Proxy-type VPNs (v2rayN, Clash)', desc: 'When the VPN creates no network adapter',
      intro: 'Some VPNs only provide a local proxy. To share them, give the app that proxy address.',
      need: ['The proxy address and port (e.g. 127.0.0.1 and 10808).'],
      steps: ['Menu → Sharing settings → turn on “Upstream proxy”.', 'Enter the type (SOCKS5 or HTTP), address and port.', 'If a system proxy is already on, the app offers “Use it”.', 'Start sharing. The Status tab should say “VPN on through proxy”.'],
      fail: ['UDP (e.g. QUIC) does not pass through an upstream proxy; apps fall back to TCP automatically.']
    }
  }
];
