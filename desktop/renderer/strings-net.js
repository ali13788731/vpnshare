// متن‌های «اتصال با کابل / شبکه» (به strings.js اضافه می‌شود)
(function () {
  const A = {
    fa: {
      netUsb: 'USB (گوشی)', netDirect: 'کابل مستقیم',
      cableCard: 'اتصال با کابل یا شبکه', cableCardSub: 'کامپیوتر به کامپیوتر، کابل شبکه، USB گوشی',
      cableTitle: 'روش‌های اتصال',
      cabH1: '۱) کامپیوتر به کامپیوتر (مودم، LAN یا وای‌فای)',
      cabB1: 'هر دو را به یک مودم/وای‌فای وصل کنید. روی اولی «اشتراک VPN» را بزنید و روی دومی «دریافت VPN» ← فقط کد ۸ رقمی. دومی خودکار اولی را پیدا می‌کند. در ویندوز یک بار «باز کردن فایروال» را بزنید.',
      cabH2: '۲) کابل شبکه مستقیم بین دو کامپیوتر',
      cabB2: 'یک کابل اترنت بین دو کامپیوتر بکشید (بدون مودم). ویندوز و مک خودشان آدرس 169.254.x.x می‌گیرند (حدود یک دقیقه صبر کنید). در لینوکس در تنظیمات شبکه‌ی آن کابل، IPv4 را روی «Link-Local» بگذارید. بعد مثل بالا فقط کد را بزنید.',
      cabH3: '۳) گوشی با کابل USB به کامپیوتر (VPN گوشی ← کامپیوتر)',
      cabB3: 'در گوشی VPN را روشن کنید و در HotShare «اشتراک VPN» را بزنید. گوشی را با کابل به کامپیوتر وصل کنید و در تنظیمات گوشی «USB tethering / اشتراک اینترنت USB» را روشن کنید. در کامپیوتر «دریافت VPN» ← کد.',
      cabH4: '۴) کامپیوتر ← گوشی با کابل USB (VPN کامپیوتر ← گوشی)',
      cabB4: 'همین کابل و همان «USB tethering» را روشن کنید. روی کامپیوتر «اشتراک VPN» را بزنید و در گوشی «دریافت VPN ← کامپیوتر» و کد را وارد کنید؛ گوشی کامپیوتر را از روی کابل پیدا می‌کند.',
      cabNote: 'اگر پیدا نشد: فایروال کامپیوتر میزبان را بررسی کنید، یا آدرس میزبان را در «کد ۸ رقمی ← آدرس میزبان» بنویسید.',
      guidesAll: 'همه‌ی راهنماها', ob6Title: 'کابل و کامپیوتر به کامپیوتر', ob6Body: 'می‌توانی VPN را بین دو کامپیوتر، با کابل شبکه یا با کابل USB گوشی هم بدهی. جزئیات هر حالت در «راهنما» هست.',
      addrTitle: 'آدرس‌های این کامپیوتر', addrNone: 'شبکه‌ای پیدا نشد',
      discOn: 'کشف خودکار روشن است (فقط با کد پیدا می‌شود)', discOff: 'کشف خودکار روشن نشد (پورت UDP پر است)'
    },
    en: {
      netUsb: 'USB (phone)', netDirect: 'Direct cable',
      cableCard: 'Cable or network connection', cableCardSub: 'Computer to computer, Ethernet cable, phone over USB',
      cableTitle: 'Ways to connect',
      cabH1: '1) Computer to computer (router, LAN or Wi-Fi)',
      cabB1: 'Put both on the same router / Wi-Fi. On the first press "Share VPN", on the second "Get VPN" and type only the 8-digit code. The second finds the first automatically. On Windows press "Open firewall" once.',
      cabH2: '2) Direct Ethernet cable between two computers',
      cabB2: 'Plug one Ethernet cable between them (no router). Windows and macOS give themselves 169.254.x.x addresses (wait about a minute). On Linux set IPv4 of that connection to "Link-Local Only". Then just type the code as above.',
      cabH3: '3) Phone over a USB cable (phone VPN → computer)',
      cabB3: 'Turn the VPN on in the phone and press "Share VPN" in HotShare. Plug the phone into the computer and enable "USB tethering" in the phone settings. On the computer press "Get VPN" and type the code.',
      cabH4: '4) Computer → phone over USB (computer VPN → phone)',
      cabB4: 'Use the same cable with "USB tethering" on. Press "Share VPN" on the computer, then on the phone choose "Get VPN → Computer" and enter the code; the phone finds the computer over the cable.',
      cabNote: 'If it is not found: check the host computer’s firewall, or type the host address under "8-digit code → host address".',
      guidesAll: 'All guides', ob6Title: 'Cable and computer to computer', ob6Body: 'You can share a VPN between two computers, over an Ethernet cable or over a phone\u2019s USB cable. Each setup has its own page in "Help".',
      addrTitle: 'This computer’s addresses', addrNone: 'No network found',
      discOn: 'Auto-discovery is on (found by code only)', discOff: 'Auto-discovery could not start (UDP port busy)'
    }
  };
  for (const l of ['fa', 'en']) Object.assign(window.HS_STRINGS[l], A[l]);
})();
