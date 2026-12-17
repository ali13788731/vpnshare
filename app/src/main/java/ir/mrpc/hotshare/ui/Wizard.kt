package ir.mrpc.hotshare.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.client.*
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.host.HostService
import kotlinx.coroutines.delay

/** True while the user is moving to another method: no auto "back", no radio switch-off. */
var switchingMethod = false

private enum class Kind { INFO, AP_NAME, WIFI_NOW }

private class Step(
    val icon: ImageVector,
    val title: String,
    val text: String,
    val ok: (() -> Boolean)? = null,
    val button: String? = null,
    val kind: Kind = Kind.INFO,
    val act: () -> Unit = {}
)

private class Choice(val icon: ImageVector, val color: Color, val name: String, val desc: String, val badge: String? = null, val onClick: () -> Unit)

@Composable
private fun <T> live(key: Any?, read: () -> T): T {
    val v by produceState(read(), key) { while (true) { value = read(); delay(500) } }
    return v
}

private fun linkUp(ctx: android.content.Context, m: String) = when (m) {
    "bt" -> Net.bluetoothOn(ctx)
    "wifi" -> Net.wifiIp(ctx) != null
    "hotspot" -> Net.hotspotIp() != null
    "usb" -> Net.usbTetherActive()
    else -> true
}

private fun linkName(fa: Boolean, m: String) = when (m) {
    "bt" -> if (fa) "بلوتوث" else "Bluetooth"
    "wifi" -> if (fa) "وای‌فای مشترک" else "Same Wi-Fi"
    "hotspot" -> if (fa) "هات‌اسپات" else "Hotspot"
    else -> if (fa) "کابل USB" else "USB cable"
}

private fun linkIcon(m: String): ImageVector = when (m) {
    "bt" -> Icons.Rounded.Bluetooth
    "wifi" -> Icons.Rounded.Wifi
    "hotspot" -> Icons.Rounded.WifiTethering
    else -> Icons.Rounded.Usb
}

private fun linkColor(m: String): Color = when (m) {
    "bt" -> Violet
    "wifi" -> Cyan
    "hotspot" -> Mint
    "usb" -> Amber
    else -> Cyan
}

@Composable
fun Wizard(receiver: Boolean, nav: Nav, actions: Actions, done: () -> Unit) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    fun t(f: String, e: String) = if (s.fa) f else e
    // 0 = what to share (sender only), 1 = method, 2.. = guide steps
    val first = if (receiver) 1 else 0
    var page by rememberSaveable { mutableIntStateOf(first) }
    var method by rememberSaveable { mutableStateOf("") }
    var forward by remember { mutableStateOf(true) }
    val info by HostService.state.collectAsState()
    LaunchedEffect(Unit) { delay(900); switchingMethod = false }
    fun goTo(p: Int) { forward = p > page; page = p }
    BackHandler(page > first) { goTo(page - 1) }

    fun perm(p: Array<String>) = Step(
        Icons.Rounded.Security, t("اجازهٔ لازم", "Permission needed"),
        t("روی دکمه بزن و «اجازه دادن» را انتخاب کن.", "Tap the button and choose Allow."),
        { Perms.has(ctx, p) }, t("دادن اجازه", "Grant")) { actions.requestPerms(p) {} }
    val wifiOn = Step(Icons.Rounded.Wifi, t("وای‌فای را روشن کن", "Turn on Wi-Fi"),
        t("برای پیدا کردن گوشی اول و وصل شدن لازم است.", "Needed to find the other phone and join it."),
        { Net.wifiEnabled(ctx) }, t("روشن کردن وای‌فای", "Turn on Wi-Fi")) { Net.openWifiPanel(ctx) }
    val btOn = Step(Icons.Rounded.Bluetooth, t("بلوتوث را روشن کن", "Turn on Bluetooth"),
        t("لازم نیست گوشی‌ها را در تنظیمات جفت (Pair) کنی. در صفحهٔ بعد روی نام گوشی اول بزن. QR و کد برای بلوتوث نیست.", "No pairing needed. On the next screen tap the other phone's name. QR and code do not work over Bluetooth."),
        { Net.bluetoothOn(ctx) }, t("روشن کردن بلوتوث", "Turn on Bluetooth")) { actions.enableBluetooth() }
    val sameWifi = Step(Icons.Rounded.Router, t("به همان وای‌فای وصل شو", "Join the same Wi-Fi"),
        t("این گوشی را به همان مودم / وای‌فایی وصل کن که گوشی دوم به آن وصل است.", "Join the same Wi-Fi network as the other phone."),
        { Net.wifiIp(ctx) != null }, t("تنظیمات وای‌فای", "Wi-Fi settings"), Kind.WIFI_NOW) { Net.openWifiSettings(ctx) }

    val steps: List<Step> = if (method.isEmpty()) emptyList() else if (receiver) when (method) {
        "bt" -> listOfNotNull(perm(Perms.bleClient()), btOn,
            if (android.os.Build.VERSION.SDK_INT < 31) Step(Icons.Rounded.LocationOn, t("موقعیت مکانی را روشن کن", "Turn on Location"),
                t("برای پیدا کردن گوشی، موقعیت مکانی باید روشن باشد.", "Location must be on so the phone can be found."),
                { Net.locationOn(ctx) }, t("روشن کردن", "Turn on")) { actions.enableLocation {} } else null)
        "hotspot" -> listOf(wifiOn, Step(Icons.Rounded.WifiTethering, t("هات‌اسپات گوشی اول", "The other phone's hotspot"),
            t("خودت دنبال نام هات‌اسپات نگرد. در صفحهٔ بعد روی نام گوشی اول بزن؛ نام (و رمز) هات‌اسپاتش خودکار می‌رسد و وصل می‌شوی. اگر به وای‌فای دیگری وصل باشی خبرت می‌کنم.",
                "Don't look for the hotspot name. On the next screen tap the other phone; its hotspot name (and password) arrive by themselves and you get joined. If you are on another Wi-Fi you will be told."),
            kind = Kind.WIFI_NOW))
        "wifi" -> listOf(wifiOn, sameWifi)
        else -> emptyList()
    } else {
        val base: List<Step> = when (method) {
            "bt" -> listOf(perm(Perms.bleHost()), btOn)
            "wifi" -> listOf(sameWifi)
            "hotspot" -> listOf(
                Step(Icons.Rounded.WifiTethering, t("هات‌اسپات را روشن کن", "Turn on the hotspot"),
                    t("هات‌اسپات گوشی را روشن کن و به برنامه برگرد. منتظر می‌مانم.", "Turn on the phone's hotspot and come back. I'll wait."),
                    { Net.hotspotIp() != null }, t("تنظیمات هات‌اسپات", "Hotspot settings")) { Net.openHotspotSettings(ctx) },
                Step(Icons.Rounded.Badge, t("نام هات‌اسپات", "Hotspot name"),
                    t("نام هات‌اسپات خودکار برای گوشی دوم فرستاده می‌شود تا به وای‌فای اشتباه وصل نشود.", "The hotspot name is sent to the other phone automatically so it never joins the wrong Wi-Fi."),
                    kind = Kind.AP_NAME))
            "usb" -> listOf(
                Step(Icons.Rounded.Usb, t("وصل کردن کابل", "Plug in the cable"), t("گوشی را با کابل USB به کامپیوتر وصل کن.", "Plug the phone into the computer with a USB cable.")),
                Step(Icons.Rounded.Settings, t("اشتراک با USB", "USB tethering"), t("در تنظیمات، «اشتراک اینترنت با USB» (USB tethering) را روشن کن.", "Turn on USB tethering in settings."),
                    { Net.usbTetherActive() }, t("باز کردن تنظیمات", "Open settings")) { Net.openHotspotSettings(ctx) })
            else -> emptyList()
        }
        base + Step(Icons.Rounded.VpnKey,
            if (Prefs.shareScope == "vpn") t("VPN را روشن کن", "Turn on your VPN") else t("VPN را روشن کن (اگر می‌خواهی)", "Turn on your VPN (optional)"),
            if (Prefs.shareScope == "vpn") t("اتصال امن (VPN) این گوشی را روشن کن.", "Turn on this phone's VPN.")
            else t("اگر می‌خواهی اتصال امن هم شیر شود، الان VPN را روشن کن.", "To share your VPN too, turn it on now."),
            { Prefs.shareScope != "vpn" || Net.isVpnActive(ctx) }, t("تنظیمات VPN", "VPN settings")) { Net.openVpnSettings(ctx) }
    }

    val step = steps.getOrNull(page - 2)
    val ok = live(page to method) { step?.ok?.invoke() ?: true }
    val total = (2 - first) + (if (steps.isEmpty()) 3 else steps.size)

    Column(Modifier.fillMaxSize()) {
        TopBar(if (receiver) s.receiveTitle else s.hostTitle, onBack = { if (page > first) goTo(page - 1) else nav.back() })
        WizardProgress(page - first, total, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        AnimatedContent(
            targetState = page,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val dir = if (forward) AnimatedContentTransitionScope.SlideDirection.Start else AnimatedContentTransitionScope.SlideDirection.End
                (slideIntoContainer(dir, tween(380)) + fadeIn(tween(380))) togetherWith (slideOutOfContainer(dir, tween(380)) + fadeOut(tween(200)))
            },
            label = "wizard"
        ) { p ->
            when {
                p == 0 -> ChoicePage(
                    t("چه چیزی می‌خواهی به گوشی دوم بدهی؟", "What do you want to give the other device?"),
                    t("یکی را انتخاب کن.", "Pick one."),
                    listOf(
                        Choice(Icons.Rounded.Public, Cyan, t("اینترنت و اتصال امن با هم", "Internet and VPN"),
                            t("گوشی دوم اینترنت ندارد و از اینترنت تو استفاده می‌کند.", "The other device has no internet and uses yours.")) { Prefs.shareScope = "all"; Prefs.save(); goTo(1) },
                        Choice(Icons.Rounded.VpnKey, Violet, t("فقط اتصال امن", "VPN only"),
                            t("گوشی دوم خودش اینترنت دارد و فقط VPN تو را می‌خواهد. اگر VPN قطع شود، اشتراک هم قطع می‌شود.", "The other device has internet and only needs your VPN. If the VPN drops, sharing stops.")) { Prefs.shareScope = "vpn"; Prefs.save(); goTo(1) }
                    ))
                p == 1 -> {
                    val vpnOnly = Prefs.shareScope == "vpn"
                    val list = if (receiver) listOf("hotspot", "bt", "wifi") else if (vpnOnly) listOf("wifi", "bt", "hotspot", "usb") else listOf("hotspot", "bt", "usb")
                    ChoicePage(
                        if (receiver) t("گوشی اول کدام روش را انتخاب کرده؟", "Which method did the other phone choose?") else t("فقط یکی از این روش‌ها را انتخاب کن", "Pick just one method"),
                        if (receiver) t("همان روشی را بزن که روی گوشی اول انتخاب شده.", "Tap the one chosen on the other phone.") else t("همه را لازم نیست روشن کنی.", "You don't need to turn them all on."),
                        list.mapIndexed { i, m ->
                            val desc = when (m) {
                                "bt" -> t("بدون وای‌فای. سرعت کمتر؛ برای پیام‌رسان و وب خوب است.", "No Wi-Fi needed. Slower; fine for chat and web.")
                                "wifi" -> t("هر دو به یک مودم وصل‌اند. سریع و ساده.", "Both on one router. Fast and simple.")
                                "hotspot" -> t("گوشی اول هات‌اسپات می‌دهد. سریع.", "The sharing phone runs a hotspot. Fast.")
                                else -> t("فقط برای کامپیوتر. پایدارترین راه.", "Computers only. Most stable.")
                            }
                            Choice(linkIcon(m), linkColor(m), linkName(s.fa, m), desc, if (i == 0 && !receiver) t("پیشنهادی", "Suggested") else null) { method = m; goTo(2) }
                        })
                }
                else -> steps.getOrNull(p - 2)?.let { st ->
                    StepPage(st, p - 1, steps.size, method, info.error)
                }
            }
        }
        if (step != null) {
            val last = page - 2 == steps.lastIndex
            GradientButton(if (!last) t("بعدی", "Next") else if (receiver) t("پیدا کردن گوشی اول", "Find the other phone") else s.startShare, {
                if (!last) goTo(page + 1) else {
                    if (receiver) Prefs.rxMethod = method else Prefs.method = method
                    Prefs.save()
                    if (receiver) done() else actions.startHost()
                }
            }, Modifier.padding(16.dp), enabled = ok)
        }
    }
}

@Composable
private fun WizardProgress(current: Int, total: Int, modifier: Modifier = Modifier) {
    val hs = LocalHs.current
    val s = LocalStrings.current
    // every segment up to and including the current one is completely full; the one just reached fills with a spring and a moving glow
    val glow = rememberInfiniteTransition(label = "wizGlow")
    val sweep by glow.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "sweep")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until total) key(i) {
                val f by animateFloatAsState(if (i <= current) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 180f), label = "seg")
                val isNow = i == current
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(hs.cardStroke)) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(Cyan, Color(0xFF4C9AFF))))
                            .drawWithContent {
                                drawContent()
                                if (isNow && f > 0.95f) {
                                    val x = size.width * sweep
                                    drawRect(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                                            startX = x - size.width * 0.25f, endX = x + size.width * 0.25f
                                        )
                                    )
                                }
                            }
                    )
                }
            }
        }
        Text(s.n(current + 1) + " / " + s.n(total), color = hs.sub, fontSize = 12.sp)
    }
}

@Composable
private fun ChoicePage(title: String, sub: String, choices: List<Choice>) {
    val hs = LocalHs.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = hs.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
        Text(sub, color = hs.sub, fontSize = 13.sp)
        Spacer(Modifier.height(4.dp))
        choices.forEachIndexed { i, c ->
            GlassCard(Modifier.fillMaxWidth().appear(i), radius = 18.dp, onClick = c.onClick) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBubble(c.icon, c.color, 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(c.name, color = hs.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (c.badge != null) Text(c.badge, color = hs.okText, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Mint.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                        Text(c.desc, color = hs.sub, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = hs.sub, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun StepPage(step: Step, index: Int, count: Int, method: String, error: String?) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ok = live(index to step.title) { step.ok?.invoke() ?: true }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(linkName(s.fa, method) + "  ·  " + s.n(index) + " / " + s.n(count), color = linkColor(method), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(linkColor(method).copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 5.dp))
        StepHero(step.icon, ok && step.ok != null, linkColor(method))
        Text(step.title, color = hs.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(step.text, color = hs.sub, fontSize = 14.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
        when (step.kind) {
            Kind.AP_NAME -> HotspotNameCard()
            Kind.WIFI_NOW -> WifiNowCard()
            else -> {}
        }
        if (step.button != null) GhostButton(step.button, step.act, Modifier.fillMaxWidth())
        if (step.ok != null) {
            AnimatedContent(ok, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "pill") { good ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (good) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(20.dp))
                        Text(if (s.fa) "انجام شد" else "Done", color = hs.okText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    } else {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Cyan, strokeWidth = 2.dp)
                        Text(if (s.fa) "منتظرم انجامش بدهی…" else "Waiting for you to do it…", color = hs.warnText, fontSize = 13.sp)
                    }
                }
            }
        }
        error?.let { Text(it, color = hs.errText, fontSize = 13.sp) }
    }
}

@Composable
private fun StepHero(icon: ImageVector, ok: Boolean, color: Color) {
    val c by animateColorAsState(if (ok) Mint else color, tween(450), label = "heroColor")
    val t = rememberInfiniteTransition(label = "hero")
    val bob by t.animateFloat(-5f, 5f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
        PulseRings(Modifier.fillMaxSize(), c, periodMs = if (ok) 3600 else 2600)
        Box(Modifier.size(100.dp).graphicsLayer { translationY = if (ok) 0f else bob }.clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
            AnimatedContent(ok, transitionSpec = { (scaleIn(spring(0.5f, 380f)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "heroIcon") { good ->
                Icon(if (good) Icons.Rounded.Check else icon, null, tint = Color.White, modifier = Modifier.size(50.dp))
            }
        }
    }
}

/** Sender, hotspot method: the name is read by itself when Android allows it, otherwise typed once. It is sent to the receiver by the host. */
@Composable
private fun HotspotNameCard() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    fun t(f: String, e: String) = if (s.fa) f else e
    val detected = live("apDetect") { Net.hotspotSsidGuess(ctx) }
    val on = live("apOn") { Net.hotspotIp() != null }
    var ssid by rememberSaveable { mutableStateOf(Prefs.apSsid) }
    var psk by rememberSaveable { mutableStateOf(Prefs.apPsk) }
    LaunchedEffect(ssid, psk) {
        delay(500)
        if (ssid.trim() != Prefs.apSsid || psk != Prefs.apPsk) { Prefs.apSsid = ssid.trim(); Prefs.apPsk = psk; Prefs.save() }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (detected != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(26.dp))
                    Column {
                        Text(t("نام هات‌اسپات شناسایی شد", "Hotspot name detected"), color = hs.sub, fontSize = 12.sp)
                        Text(detected, color = hs.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(t("این نام خودکار برای گوشی دوم فرستاده می‌شود.", "This name is sent to the other phone automatically."), color = hs.okText, fontSize = 12.5.sp)
            } else {
                Text(
                    if (on) t("اندروید اجازه نمی‌دهد نام هات‌اسپات را بخوانم. یک بار بنویس؛ ذخیره می‌شود و خودکار برای گوشی دوم فرستاده می‌شود.", "Android does not let me read the hotspot name. Type it once; it is saved and sent to the other phone automatically.")
                    else t("هات‌اسپات هنوز روشن نیست. روشنش کن؛ نامش را خودکار می‌خوانم.", "The hotspot is not on yet. Turn it on and I will try to read its name."),
                    color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                OutlinedTextField(ssid, { ssid = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(s.wifiNetwork) })
                val dn = Net.deviceName(ctx)
                if (ssid.isBlank() && dn.isNotBlank()) Text(t("استفاده از نام گوشی: ", "Use the phone name: ") + dn, color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.pressable { ssid = dn }.clip(RoundedCornerShape(8.dp)).background(Cyan.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 6.dp))
            }
            OutlinedTextField(psk, { psk = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(s.wifiPassword + t(" (اختیاری)", " (optional)")) })
            Text(t("با رمز، گوشی دوم بدون هیچ کاری وصل می‌شود.", "With the password the other phone joins with no effort."), color = hs.sub, fontSize = 12.sp)
        }
    }
}

@Composable
private fun WifiNowCard() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val on = live("wnOn") { Net.isWifiConnected(ctx) }
    val name = live("wnName") { if (Net.isWifiConnected(ctx)) Net.currentSsid(ctx) else null }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBubble(Icons.Rounded.Wifi, if (on) Cyan else hs.sub, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(if (s.fa) "وای‌فای فعلی تو" else "Your current Wi-Fi", color = hs.sub, fontSize = 12.sp)
                Text(
                    when { !on -> if (s.fa) "به هیچ وای‌فایی وصل نیستی" else "Not on any Wi-Fi"; name != null -> name; else -> if (s.fa) "وصل است" else "Connected" },
                    color = hs.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The chosen method went off, or the other side dropped: say so and offer to fix it or pick another. */
@Composable
fun LinkGuard(actions: Actions, nav: Nav) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    fun t(f: String, e: String) = if (s.fa) f else e
    val host by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val sharing = host.running
    val m = if (sharing) Prefs.method else Prefs.rxMethod
    val up = live(m) { linkUp(ctx, m) }
    val peers = if (m == "bt") host.btLinks else host.clients
    var had by remember { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    LaunchedEffect(sharing, peers) {
        if (!sharing) { had = false; lost = false }
        else if (peers > 0) { had = true; lost = false }
        else if (had) { delay(4000); had = false; lost = true }
    }
    val failed = (flow as? ConnFlow.Failed)?.error
    val rxLost = !sharing && failed in listOf(ConnError.BT_LOST, ConnError.WIFI_LOST, ConnError.LOST, ConnError.HOST_STOPPED)
    val rxDown = !sharing && !up && (flow is ConnFlow.Done || rxLost)
    var seen by remember(failed) { mutableStateOf(false) }
    if (m.isEmpty() || switchingMethod || !((sharing && (!up || lost)) || rxDown || (rxLost && !seen))) return
    val name = linkName(s.fa, m)
    AlertDialog(
        onDismissRequest = {},
        containerColor = LocalHs.current.bg2,
        title = { Text(t("اتصال $name قطع شد", "$name connection lost"), fontSize = 18.sp) },
        text = { Text(if (!up) t("$name را دوباره روشن کن، یا روش دیگری انتخاب کن.", "Turn $name on again, or choose another method.")
            else t("طرف مقابل قطع شد. $name را روی هر دو دستگاه بررسی کن.", "The other side dropped. Check $name on both devices."), fontSize = 14.sp) },
        confirmButton = { TextButton(onClick = {
            when {
                up -> { lost = false; seen = true }
                m == "bt" -> actions.enableBluetooth()
                m == "wifi" || (m == "hotspot" && !sharing) -> Net.openWifiPanel(ctx)
                else -> Net.openHotspotSettings(ctx)
            }
        }) { Text(if (up) t("باشه", "OK") else t("روشن کردن", "Turn on")) } },
        dismissButton = { TextButton(onClick = {
            switchingMethod = true; lost = false; seen = true
            val target = if (sharing) Screen.HOST else Screen.RECEIVE
            if (sharing) actions.stopHost() else Connector.disconnect()
            nav.tab(Screen.HOME); nav.go(target)
        }) { Text(t("روش دیگر", "Another method")) } }
    )
}
