# رشته‌های موبایل + بازنویسی‌های مخصوص کامپیوتر ⇒ renderer/strings.js
import json
m = json.load(open('build/strings_mobile.json', encoding='utf8'))
fa, en = m['fa'], m['en']
def D(key, f, e): fa[key] = f; en[key] = e

D('tagline','اشتراک امن VPN بین کامپیوتر و گوشی','Share VPN between your computer and phone')
D('shareDesc','VPN این کامپیوتر را به گوشی و دستگاه‌های نزدیک بده','Let your phone and nearby devices use this computer’s VPN')
D('receiveDesc','از VPN یک گوشی یا کامپیوتر دیگر استفاده کن','Use the VPN of a phone or another computer')
D('navHome','خانه','Home')
# میزبان
D('stepNetwork','شبکه','Network')
D('netOn','به شبکه وصل است','Connected to a network')
D('netOff','به هیچ شبکه‌ای وصل نیستی','Not connected to any network')
D('netWifi','وای‌فای','Wi-Fi'); D('netEthernet','کابل شبکه','Ethernet'); D('netHotspot','هات‌اسپات این کامپیوتر','This computer’s hotspot'); D('netOther','شبکه','Network')
D('openNet','تنظیمات وای‌فای','Wi-Fi settings')
D('vpnOn','VPN شما فعال است','Your VPN is active')
D('vpnProxyOn','پراکسی VPN شما در دسترس است','Your VPN proxy is reachable')
D('vpnOff','VPN پیدا نشد','No VPN found')
D('vpnNote','اول برنامه VPN خودت را روشن کن، بعد به اینجا برگرد. اگر VPN شما از نوع «پراکسی» است (مثل v2rayN یا Clash) از منو ← تنظیمات اشتراک، پراکسی را وارد کن. بدون VPN، اینترنت دیگران بدون VPN خارج می‌شود.','Turn your VPN on first. If it is a proxy-style VPN (v2rayN, Clash…) enter it under Menu → Sharing settings. Without a VPN, others’ traffic leaves unprotected.')
D('proxyDetected','یک پراکسی روی سیستم فعال است:','A system proxy is active:')
D('useDetected','استفاده به‌عنوان VPN','Use it as the VPN')
D('hostPortBusy','پورت اتصال را برنامه‌ی دیگری گرفته است. «کد جدید» بساز و دوباره شروع کن.','The connection port is used by another app. Create a new code and start again.')
D('ownVpnBusy','در حال دریافت VPN هستی؛ هم‌زمان نمی‌شود VPN داد. اول اتصال را قطع کن.','You’re receiving a VPN right now; you can’t share at the same time. Disconnect first.')
D('tabConnect','QR و کد','QR & code')
D('qrAfterStart','با شروع اشتراک، QR هم ساخته می‌شود. کد را همین حالا هم می‌شود به دوستت داد.','The QR appears once sharing starts. You can already give the code to your friend.')
D('scanHint','این QR را با برنامه‌ی HotShare روی گوشی دوم اسکن کنید','Scan this QR with HotShare on the other phone')
D('sameNetNote','گوشی باید به همین شبکه (وای‌فای یا هات‌اسپات این کامپیوتر) وصل باشد.','The phone must be on the same network (Wi-Fi, or this computer’s hotspot).')
D('firewallNote','اگر گوشی وصل نشد، فایروال را برای این برنامه باز کن.','If the phone can’t connect, allow this app through the firewall.')
D('openFirewall','باز کردن پورت در فایروال','Open the port in the firewall')
D('firewallDone','پورت باز شد','Port opened'); D('firewallFail','برای باز کردن پورت برنامه را «به‌صورت مدیر» اجرا کن یا فایروال را دستی تنظیم کن.','Run the app as administrator or allow it in your firewall manually.')
D('hostNetName','شبکه‌ی ثبت‌شده','Saved network')
D('shareOn','اشتراک روی','Sharing on')
D('hostAddress','آدرس این کامپیوتر','This computer’s address')
D('ifaceTitle','کارت شبکه‌ی اشتراک','Sharing network adapter'); D('ifaceDesc','آدرس این کارت در QR قرار می‌گیرد','Its address goes into the QR code'); D('ifaceAuto','خودکار','Automatic')
D('hotspotDetails','مشخصات وای‌فای','Wi-Fi details')
D('hotspotDetailsDesc','نام و رمز وای‌فای یا هات‌اسپات را یک‌بار ذخیره کنید تا گوشی خودکار وصل شود','Save the Wi-Fi / hotspot name and password once so the phone can join automatically')
D('hostHotspotName','نام وای‌فای','Wi-Fi name')
D('hostHotspotHint','نام و رمز وای‌فای را ثبت کن تا گوشی دوم نام را ببیند و بتواند خودکار وصل شود.','Save the Wi-Fi name and password so the other phone sees the name and can join automatically.')
D('autoHotspot','هات‌اسپات خودکار','Auto hotspot'); D('autoHotspotDesc','اگر شبکه‌ای نبود، هات‌اسپات بساز (فقط لینوکس)','Create a hotspot when there is no network (Linux only)')
D('autoStart','شروع خودکار اشتراک','Auto-start sharing'); D('autoStartDesc','هنگام باز شدن برنامه','When the app opens')
D('autoApprove','تأیید خودکار دستگاه‌ها','Approve devices automatically'); D('autoApproveDesc','اگر خاموش باشد، برای هر دستگاه جدید می‌پرسد (کد درست باشد یا نه)','If off, you are asked about every new device')
D('approveBody','می‌خواهد از VPN شما استفاده کند.','wants to use your VPN.')
# تنظیمات
D('keepOn','بیدار ماندن سیستم','Keep the computer awake'); D('keepOnDesc','هنگام اشتراک یا اتصال، خواب نرود','Don’t sleep while sharing or connected')
D('battery','اجرا در پس‌زمینه','Run in the background'); D('batteryDesc','بستن پنجره، برنامه را در سینی سیستم نگه می‌دارد','Closing the window keeps the app in the tray')
D('launchAtLogin','اجرا با روشن شدن سیستم','Launch at login'); D('launchAtLoginDesc','برنامه همراه ورود به سیستم باز شود','Start the app when you sign in')
D('startHidden','شروع در سینی','Start in the tray'); D('startHiddenDesc','بدون نمایش پنجره باز شود','Open without showing the window')
D('menuShareDesc','کد اتصال، پراکسی VPN، تأیید دستگاه‌ها، شبکه','Connection code, VPN proxy, approvals, network')
D('menuGeneralDesc','پس‌زمینه، بیداری سیستم و آموزش','Background, wake lock and tutorial')
D('menuRecv','تنظیمات دریافت','Receive settings'); D('menuRecvDesc','پراکسی سیستم و پورت محلی','System proxy and local port')
D('setSysProxy','تنظیم پراکسی سیستم','Set the system proxy'); D('setSysProxyDesc','هنگام اتصال، مرورگرها و برنامه‌ها خودکار از VPN استفاده کنند و بعد از قطع، به حالت قبل برگردند','While connected, browsers and apps use the VPN automatically; it is restored on disconnect')
D('localPort','پورت پراکسی محلی','Local proxy port'); D('localPortDesc','SOCKS5 و HTTP روی 127.0.0.1','SOCKS5 and HTTP on 127.0.0.1')
D('upstreamTitle','پراکسی VPN این کامپیوتر','This computer’s VPN proxy'); D('upstreamDesc','اگر VPN شما پراکسی دارد (v2rayN، Clash، …) ترافیک مهمان‌ها از آن عبور کند','If your VPN exposes a proxy (v2rayN, Clash…), guests’ traffic goes through it')
D('upUse','استفاده از پراکسی','Use the proxy'); D('upType','نوع','Type'); D('upHost','آدرس','Address'); D('upPort','پورت','Port'); D('upUser','نام کاربری (اختیاری)','Username (optional)'); D('upPass','رمز (اختیاری)','Password (optional)')
D('upNoUdp','با پراکسی بالادستی، UDP (مثل QUIC) عبور نمی‌کند و برنامه‌ها خودشان به TCP برمی‌گردند.','With an upstream proxy UDP (e.g. QUIC) is not forwarded; apps fall back to TCP.')
D('platformNote','نام و رمز را همان‌طور که روی وای‌فای/هات‌اسپات است وارد کن.','Enter the name and password exactly as they are on your Wi-Fi / hotspot.')
# دریافت
D('receiveHeader','دریافت VPN','Get VPN')
D('recvMy','این کامپیوتر','This computer')
D('recvIntro','کد ۸ رقمی یا لینک را از میزبان بگیر؛ یا QR او را اسکن کن.','Get the 8-digit code or link from the host, or scan its QR.')
D('recvSharingBlocks','الان در حال اشتراک‌گذاری هستی. برای دریافت VPN اول اشتراک را متوقف کن.','You’re sharing right now. Stop sharing before you receive a VPN.')
D('pasteLink','چسباندن لینک','Paste link'); D('linkTitle','لینک HotShare','HotShare link'); D('linkSub','لینک hotshare:// را که میزبان کپی کرده بچسبان','Paste the hotshare:// link the host copied')
D('codeSub','کدی که روی دستگاه میزبان نمایش داده می‌شود را وارد کنید','Type the code shown on the host device')
D('hostAddr','آدرس میزبان (اختیاری)','Host address (optional)'); D('hostAddrHint','فقط اگر خودکار پیدا نشد. مثلاً 192.168.1.20','Only if it isn’t found automatically, e.g. 192.168.1.20')
D('connectBtn','اتصال','Connect'); D('invalidLink','لینک یا کد معتبر نیست','Not a valid link or code')
D('copyLink','کپی لینک','Copy link')
D('scanTitle','اسکن QR','Scan QR'); D('scanNoCam','دوربینی پیدا نشد یا دسترسی داده نشد.','No camera found or access was denied.')
D('scanNoLib','اسکن با دوربین روی این نصب فعال نیست (کتابخانه‌ی jsQR نصب نشده). از «کد» یا «لینک» استفاده کن.','Camera scanning is unavailable in this install (jsQR missing). Use the code or link instead.')
D('stageWifi','بررسی شبکه و وای‌فای','Checking network & Wi-Fi')
D('stageTunnel','ساخت پل امن VPN','Creating the secure bridge')
D('doneProxySet','پراکسی سیستم تنظیم شد؛ مرورگرها و بیشتر برنامه‌ها از این VPN استفاده می‌کنند.','The system proxy is set; browsers and most apps now use this VPN.')
D('doneProxyManual','پراکسی سیستم خودکار تنظیم نشد. دستی روی آدرس زیر بگذار:','Couldn’t set the system proxy. Set it manually to:')
D('doneProxyOff','تنظیم پراکسی سیستم خاموش است. برنامه‌ات را روی آدرس زیر تنظیم کن:','System proxy is off. Point your app at:')
D('localProxy','پراکسی محلی','Local proxy')
D('connectedKeepsRunning','VPN وصل است و ادامه دارد، مگر اینکه «قطع اتصال» را بزنی. با قطع شدن، پراکسی سیستم به حالت قبل برمی‌گردد.','The VPN stays connected unless you tap Disconnect. The system proxy is restored when it ends.')
D('errNative','پل محلی اجرا نشد (پورت اشغال است؟).','The local bridge failed to start (is the port busy?).')
D('openWifiSettings','باز کردن تنظیمات وای‌فای','Open Wi-Fi settings')
D('wgNetwork','نام وای‌فای','Wi-Fi name')
D('wgUnknownName','وای‌فای یا هات‌اسپات میزبان','The host’s Wi-Fi or hotspot')
D('wgAskName','نام شبکه را از میزبان بپرس؛ میزبان آن را در صفحه‌ی «اشتراک VPN» می‌بیند.','Ask the host for the network name; the host sees it on the Share VPN screen.')
# راه‌اندازی
D('setupTitle','آماده‌سازی','Get ready'); D('setupRowDesc','شبکه، VPN، پراکسی و دوربین را یک‌جا ببین','Check network, VPN, proxy and camera in one place')
D('menuSetupDesc','شبکه، VPN و فایروال','Network, VPN and firewall')
D('setupIntro','وضعیت واقعی همین کامپیوتر را اینجا می‌بینی. روی مورد نارنجی بزن تا تنظیمات مربوط باز شود.','This is the live state of this computer. Tap an orange item to open the matching settings.')
D('setupReceiverTitle','اگر می‌خواهی VPN بگیری','If you want to get a VPN'); D('setupHostTitle','اگر می‌خواهی VPN بدهی','If you want to share a VPN'); D('setupAllReady','همه‌چیز آماده است','All set')
D('reqNet','اتصال به شبکه','Network connection'); D('reqNetDesc','برای رسیدن به دستگاه میزبان','To reach the host device')
D('reqCamera','دوربین','Camera'); D('reqCameraDesc','فقط برای اسکن QR (اختیاری)','Only for scanning QR codes (optional)')
D('reqSysProxy','پراکسی سیستم','System proxy'); D('reqSysProxyDesc','برای عبور مرورگرها از VPN دریافتی','So browsers use the received VPN')
D('reqVpn','VPN روشن','VPN on'); D('reqVpnDesc','VPN یا پراکسی VPN خودت را روشن کن','Turn on your VPN or its proxy')
D('reqHotspot','هات‌اسپات','Hotspot'); D('reqHotspotDesc','اختیاری: اگر وای‌فای مشترک ندارید، هات‌اسپات این کامپیوتر را روشن کنید','Optional: if you share no Wi-Fi, turn on this computer’s hotspot')
D('reqFirewall','فایروال','Firewall'); D('reqFirewallDesc','برای ورود اتصال گوشی به پورت برنامه','So the phone can reach the app’s port')
D('fixOpen','باز کردن','Open')
D('statusOk','آماده','Ready'); D('statusNo','آماده نیست','Not ready'); D('statusMaybe','بررسی کن','Check')
D('privacy','HotShare هیچ داده‌ای جمع‌آوری نمی‌کند، تبلیغ ندارد و به سرور خارجی وصل نمی‌شود. ترافیک فقط بین دو دستگاه و با کد اتصال رد‌وبدل می‌شود. کد را فقط به افراد مورد اعتماد بدهید. وقتی VPN می‌دهی، دیگران می‌توانند از اینترنت تو استفاده کنند.','HotShare collects no data, shows no ads and talks to no external server. Traffic only flows between the two devices, protected by the pairing code. Share the code only with people you trust. While sharing, others use your internet connection.')
D('trayOpen','باز کردن HotShare','Open HotShare'); D('trayQuit','خروج','Quit')
D('notifTitle','HotShare در حال اشتراک‌گذاری است','HotShare is sharing your VPN')
D('minimizedNote','برنامه در سینی سیستم ادامه می‌دهد','The app keeps running in the tray')
# آموزش
D('ob1Body','VPN این کامپیوتر را به گوشی بده، یا با VPN گوشی دوستت از کامپیوتر وصل شو. بدون حساب، بدون سرور.','Give your phone this computer’s VPN, or use a friend’s phone VPN on your computer. No account, no server.')
D('ob2Title','اگر VPN داری: «اشتراک VPN»','You have a VPN: “Share VPN”')
D('ob2Body','اول VPN خودت را روشن کن. بعد «اشتراک VPN» و «شروع اشتراک» را بزن. QR را با HotShare روی گوشی اسکن کن یا کد ۸ رقمی را بزن.','Turn your VPN on first, then Share VPN → Start sharing. Scan the QR with HotShare on your phone or type the 8-digit code.')
D('ob3Title','اگر VPN نداری: «دریافت VPN»','You need a VPN: “Get VPN”')
D('ob3Body','«دریافت VPN» را بزن، کد ۸ رقمی یا لینک میزبان را وارد کن (یا QR را با دوربین اسکن کن). برنامه پراکسی سیستم را خودکار تنظیم می‌کند.','Tap Get VPN, enter the host’s 8-digit code or link (or scan the QR). The app sets the system proxy for you.')
D('ob4Title','هر دو روی یک شبکه باشید','Be on the same network')
D('ob4Body','کامپیوتر و گوشی باید روی یک وای‌فای باشند، یا یکی به هات‌اسپات دیگری وصل شود. اگر نبودی، برنامه نام وای‌فای را نشان می‌دهد و تنظیمات را باز می‌کند.','Computer and phone must share a Wi-Fi, or one joins the other’s hotspot. If not, the app shows the network name and opens the settings.')
D('ob5Body','این آموزش را هر وقت خواستی از «منو ← عمومی» دوباره ببین.','Replay this tutorial any time from Menu → General.')

D('helpHostCardBody','این کامپیوتر «میزبان» می‌شود. لازم داری: ۱) VPN روشن ۲) شبکه‌ی مشترک با گوشی ۳) در صورت نیاز باز بودن پورت فایروال.','This computer becomes the host. You need: 1) VPN on 2) a network shared with the phone 3) the firewall port open if needed.')
D('helpClientCardBody','این کامپیوتر «دریافت‌کننده» می‌شود. لازم داری: ۱) شبکه‌ی مشترک با میزبان ۲) کد ۸ رقمی یا لینک ۳) میزبانی که اشتراک را شروع کرده.','This computer becomes the receiver. You need: 1) a network shared with the host 2) the 8-digit code or link 3) a host that started sharing.')
D('helpMethodsTitle','سه روش اتصال (فقط یکی کافی است)','Three ways to connect (you only need one)')
D('helpMethodRadar','کد ۸ رقمی (ساده‌ترین)','8-digit code (easiest)'); D('helpMethodRadarDesc','کد را روی دستگاه میزبان ببین و اینجا بزن. آدرس میزبان خودکار پیدا می‌شود.','Read the code on the host and type it here. The host is found automatically.')
D('helpMethodQr','اسکن QR','Scan QR'); D('helpMethodQrDesc','با دوربین کامپیوتر QR میزبان را اسکن کن.','Scan the host’s QR with this computer’s camera.')
D('helpMethodCode','لینک','Link'); D('helpMethodCodeDesc','میزبان می‌تواند لینک hotshare:// را کپی کند و برایت بفرستد.','The host can copy the hotshare:// link and send it to you.')
D('helpMethodsDesc','کد، QR یا لینک','Code, QR or link')
D('helpWifiDesc','چرا باید روی یک شبکه باشیم؟','Why must we share a network?')
D('helpFaqTitle','مشکل دارم','Something’s wrong')

lists = {
 'helpHost': (["VPN خودت را روشن کن (از خود برنامه VPN).","برنامه را باز کن و «اشتراک VPN» را بزن.","اگر VPN تو پراکسی دارد (v2rayN، Clash…) آن را در «منو ← تنظیمات اشتراک» وارد کن.","«شروع اشتراک» را بزن. QR یا کد ۸ رقمی ساخته می‌شود.","روی گوشی HotShare را باز کن ← «دریافت VPN» ← QR را اسکن کن یا کد را بزن.","تا وقتی دیگران وصل‌اند برنامه را نبند. برای پایان «توقف اشتراک» را بزن."],
   ["Turn on your VPN (from your VPN app).","Open this app and tap Share VPN.","If your VPN has a proxy (v2rayN, Clash…) enter it under Menu → Sharing settings.","Tap Start sharing. A QR and an 8-digit code appear.","On the phone open HotShare → Get VPN → scan the QR or type the code.","Keep the app running while others are connected. Tap Stop sharing when you’re done."]),
 'helpClient': (["مطمئن شو روی همین کامپیوتر VPN دیگری روشن نیست.","«دریافت VPN» را بزن.","کد ۸ رقمی (یا لینک) میزبان را وارد کن؛ یا QR را اسکن کن.","اگر روی شبکه‌ی میزبان نبودی، برنامه نام وای‌فای را نشان می‌دهد و تنظیمات را باز می‌کند؛ همان را انتخاب کن. وقتی وصل شدی خودش ادامه می‌دهد.","وقتی «متصل شدید» را دیدی، مرورگرت از VPN میزبان می‌گذرد."],
   ["Make sure no other VPN is on, on this computer.","Tap Get VPN.","Type the host’s 8-digit code (or link), or scan the QR.","If you’re not on the host’s network the app shows its name and opens your Wi-Fi settings; join it and the app carries on by itself.","When you see “You’re connected”, your browser goes through the host’s VPN."]),
 'helpWifiBody': (["دریافت‌کننده و میزبان باید به هم برسند: یا روی یک وای‌فای/کابل، یا یکی به هات‌اسپات دیگری وصل شود.","اگر نام و رمز وای‌فای میزبان را بداند (QR یا ثبت‌شده)، برنامه خودش وصل می‌شود؛ وگرنه تنظیمات را باز می‌کند.","وقتی به شبکه‌ی درست وصل شدی، برنامه خودکار ادامه می‌دهد.","اگر رمز عوض شود یا ارتباط قطع شود، برنامه دلیلش را با پیام مشخص نشان می‌دهد."],
   ["Receiver and host must be able to reach each other: the same Wi-Fi / LAN, or one joins the other’s hotspot.","If it knows the host’s Wi-Fi name and password (QR or saved) it joins by itself; otherwise it opens your Wi-Fi settings.","Once you’re on the right network the app carries on automatically.","If the password changes or the link drops, the app tells you exactly why."]),
}
faq = ([["گوشی وصل نمی‌شود","هر دو روی یک وای‌فای باشید و میزبان «شروع اشتراک» را زده باشد. روی ویندوز اگر پیام فایروال آمد «اجازه» را بزن؛ یا از «آماده‌سازی» پورت را باز کن."],
 ["وصل شدم ولی اینترنت ندارم","VPN روی دستگاه میزبان باید خودش وصل و سالم باشد. اول همان‌جا تستش کن. اگر VPN از نوع پراکسی است آن را در تنظیمات اشتراک وارد کن."],
 ["مرورگر از VPN عبور نمی‌کند","مطمئن شو «تنظیم پراکسی سیستم» روشن است. برنامه‌هایی که پراکسی سیستم را نمی‌خوانند را روی آدرس 127.0.0.1 و پورتی که در صفحه‌ی اتصال می‌بینی تنظیم کن."],
 ["QR با دوربین اسکن نمی‌شود","نور را بیشتر کن یا به‌جای آن کد ۸ رقمی یا لینک را بزن."],
 ["پراکسی سیستم بعد از بستن برنامه مانده","برنامه هنگام خروج آن را برمی‌گرداند. اگر بد بسته شد، دفعه‌ی بعد که باز کنی خودکار برمی‌گردد."]],
 [["The phone won’t connect","Be on the same Wi-Fi and make sure the host tapped Start sharing. On Windows allow the firewall prompt, or open the port from Get ready."],
 ["Connected but no internet","The VPN on the host device must itself be connected and working. Test it there first. For proxy-style VPNs enter the proxy in Sharing settings."],
 ["My browser doesn’t use the VPN","Make sure “Set the system proxy” is on. For apps that ignore the system proxy, point them to 127.0.0.1 and the port shown on the connected screen."],
 ["The QR won’t scan","Add more light, or type the 8-digit code or link instead."],
 ["System proxy stayed on after closing","The app restores it on exit. If it quit badly, it is restored the next time you open it."]])
out = {'fa': fa, 'en': en,
       'lists': {k: {'fa': v[0], 'en': v[1]} for k, v in lists.items()},
       'faq': {'fa': faq[0], 'en': faq[1]}}
open('renderer/strings.js','w',encoding='utf8').write('/* generated by build/make-strings.py */\nwindow.HS_STRINGS = ' + json.dumps(out, ensure_ascii=False) + ';\n')
print('keys fa', len(fa))
