package ir.mrpc.hotshare.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

private class Step(val text: String, val ok: () -> Boolean = { true }, val button: String? = null, val act: () -> Unit = {})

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

@Composable
fun Wizard(receiver: Boolean, nav: Nav, actions: Actions, done: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    fun t(f: String, e: String) = if (s.fa) f else e
    // 0 = what to share (sender only), 1 = method, 2.. = guide steps
    val first = if (receiver) 1 else 0
    var page by rememberSaveable { mutableIntStateOf(first) }
    var method by rememberSaveable { mutableStateOf("") }
    var editAp by remember { mutableStateOf(false) }
    val info by HostService.state.collectAsState()
    LaunchedEffect(Unit) { delay(900); switchingMethod = false }
    BackHandler(page > first) { page-- }
    if (editAp) HotspotDetailsSheet(Prefs.apSsid, Prefs.apPsk, { a, b -> Prefs.apSsid = a; Prefs.apPsk = b; Prefs.save(); editAp = false }, { editAp = false })

    fun perm(p: Array<String>) = Step(
        t("اجازهٔ لازم را بده. روی دکمه بزن و «اجازه دادن» را انتخاب کن.", "Grant the permission: tap the button and choose Allow."),
        { Perms.has(ctx, p) }, t("دادن اجازه", "Grant")) { actions.requestPerms(p) {} }
    val wifiOn = Step(t("وای‌فای این گوشی را روشن کن.", "Turn on Wi-Fi on this phone."), { Net.wifiEnabled(ctx) }, t("روشن کردن وای‌فای", "Turn on Wi-Fi")) { Net.openWifiPanel(ctx) }
    val btOn = Step(t("بلوتوث را روشن کن. لازم نیست گوشی‌ها را در تنظیمات جفت (Pair) کنی. در صفحهٔ بعد روی نام گوشی اول بزن (QR و کد برای بلوتوث نیست).", "Turn on Bluetooth. No pairing needed. On the next screen tap the other phone's name (QR and code do not work over Bluetooth)."), { Net.bluetoothOn(ctx) }, t("روشن کردن بلوتوث", "Turn on Bluetooth")) { actions.enableBluetooth() }
    val sameWifi = Step(t("این گوشی را به همان مودم / وای‌فایی وصل کن که گوشی دوم به آن وصل است.", "Join the same Wi-Fi network as the other phone."), { Net.wifiIp(ctx) != null }, t("تنظیمات وای‌فای", "Wi-Fi settings")) { Net.openWifiSettings(ctx) }

    val steps: List<Step> = if (receiver) when (method) {
        "bt" -> listOfNotNull(perm(Perms.bleClient()), btOn,
            if (android.os.Build.VERSION.SDK_INT < 31) Step(t("برای پیدا کردن گوشی، موقعیت مکانی را روشن کن.", "Turn on Location so the phone can be found."), { Net.locationOn(ctx) }, t("روشن کردن", "Turn on")) { actions.enableLocation {} } else null)
        "hotspot" -> listOf(wifiOn, Step(t("مطمئن شو گوشی اول هات‌اسپاتش را روشن کرده. بعد روی نام آن بزن یا QR را اسکن کن؛ برنامه وصل می‌شود.", "Make sure the other phone's hotspot is on, then tap its name or scan its QR code.")))
        "wifi" -> listOf(wifiOn, sameWifi)
        else -> emptyList()
    } else when (method) {
        "bt" -> listOf(perm(Perms.bleHost()), btOn)
        "wifi" -> listOf(sameWifi)
        "hotspot" -> listOf(
            Step(t("هات‌اسپات گوشی را روشن کن و به برنامه برگرد. منتظر می‌مانم.", "Turn on the phone's hotspot and come back. I'll wait."), { Net.hotspotIp() != null }, t("تنظیمات هات‌اسپات", "Hotspot settings")) { Net.openHotspotSettings(ctx) },
            Step(t("نام و رمز هات‌اسپات را اینجا بنویس تا گوشی دوم خودکار وصل شود (اختیاری).", "Enter the hotspot name and password so the other phone joins by itself (optional)."), button = t("وارد کردن نام و رمز", "Enter name and password")) { editAp = true })
        "usb" -> listOf(
            Step(t("گوشی را با کابل USB به کامپیوتر وصل کن.", "Plug the phone into the computer with a USB cable.")),
            Step(t("در تنظیمات، «اشتراک اینترنت با USB» (USB tethering) را روشن کن.", "Turn on USB tethering in settings."), { Net.usbTetherActive() }, t("باز کردن تنظیمات", "Open settings")) { Net.openHotspotSettings(ctx) })
        else -> emptyList()
    } + Step(
        if (Prefs.shareScope == "vpn") t("اتصال امن (VPN) این گوشی را روشن کن.", "Turn on this phone's VPN.")
        else t("اگر می‌خواهی اتصال امن هم شیر شود، الان VPN را روشن کن.", "To share your VPN too, turn it on now."),
        { Prefs.shareScope != "vpn" || Net.isVpnActive(ctx) }, t("تنظیمات VPN", "VPN settings")) { Net.openVpnSettings(ctx) }

    val step = steps.getOrNull(page - 2)
    val ok = live(page to method) { step?.ok?.invoke() ?: true }

    Column(Modifier.fillMaxSize()) {
        TopBar(if (receiver) s.receiveTitle else s.hostTitle, onBack = { if (page > first) page-- else nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            fun title(x: String): @Composable () -> Unit = { Text(x, color = hs.text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            @Composable fun choice(name: String, desc: String, onClick: () -> Unit) = GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
                Column(Modifier.padding(16.dp)) {
                    Text(name, color = hs.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(desc, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
            when {
                page == 0 -> {
                    title(t("چه چیزی می‌خواهی به گوشی دوم بدهی؟", "What do you want to give the other device?"))()
                    choice(t("اینترنت و اتصال امن با هم", "Internet and VPN"), t("گوشی دوم اینترنت ندارد و از اینترنت تو استفاده می‌کند.", "The other device has no internet and uses yours.")) { Prefs.shareScope = "all"; Prefs.save(); page = 1 }
                    choice(t("فقط اتصال امن", "VPN only"), t("گوشی دوم خودش اینترنت دارد و فقط VPN تو را می‌خواهد. اگر VPN قطع شود، اشتراک هم قطع می‌شود.", "The other device has internet and only needs your VPN. If the VPN drops, sharing stops.")) { Prefs.shareScope = "vpn"; Prefs.save(); page = 1 }
                }
                page == 1 -> {
                    title(if (receiver) t("گوشی اول کدام روش را انتخاب کرده؟", "Which method did the other phone choose?") else t("فقط یکی از این روش‌ها را انتخاب کن", "Pick just one method"))()
                    val vpnOnly = Prefs.shareScope == "vpn"
                    val list = if (receiver) listOf("hotspot", "bt", "wifi") else if (vpnOnly) listOf("wifi", "bt", "hotspot", "usb") else listOf("hotspot", "bt", "usb")
                    list.forEachIndexed { i, m ->
                        val desc = when (m) {
                            "bt" -> t("بدون وای‌فای. سرعت کمتر؛ برای پیام‌رسان و وب خوب است.", "No Wi-Fi needed. Slower; fine for chat and web.")
                            "wifi" -> t("هر دو به یک مودم وصل‌اند. سریع و ساده.", "Both on one router. Fast and simple.")
                            "hotspot" -> t("گوشی اول هات‌اسپات می‌دهد. سریع.", "The sharing phone runs a hotspot. Fast.")
                            else -> t("فقط برای کامپیوتر. پایدارترین راه.", "Computers only. Most stable.")
                        }
                        choice(linkName(s.fa, m) + if (i == 0 && !receiver) t("  (پیشنهادی)", "  (suggested)") else "", desc) { method = m; page = 2 }
                    }
                }
                step != null -> {
                    title(t("مرحلهٔ ${s.n(page - 1)} از ${s.n(steps.size)} — ", "Step ${page - 1} of ${steps.size} — ") + linkName(s.fa, method))()
                    Text(step.text, color = hs.text, fontSize = 15.sp, lineHeight = 26.sp)
                    if (step.button != null) GhostButton(step.button, step.act, Modifier.fillMaxWidth())
                    if (!ok) Text(t("منتظرم انجامش بدهی…", "Waiting for you to do it…"), color = hs.warnText, fontSize = 13.sp)
                    else if (step.button != null) Text("✓", color = Mint, fontSize = 22.sp)
                    info.error?.let { Text(it, color = hs.errText, fontSize = 13.sp) }
                }
            }
        }
        if (step != null) {
            val last = page - 2 == steps.lastIndex
            GradientButton(if (!last) t("بعدی", "Next") else if (receiver) t("پیدا کردن گوشی اول", "Find the other phone") else s.startShare, {
                if (!last) page++ else {
                    if (receiver) Prefs.rxMethod = method else Prefs.method = method
                    Prefs.save()
                    if (receiver) done() else actions.startHost()
                }
            }, Modifier.padding(16.dp), enabled = ok)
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
