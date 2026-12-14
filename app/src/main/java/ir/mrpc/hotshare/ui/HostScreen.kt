package ir.mrpc.hotshare.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.client.ConnFlow
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.host.ApMode
import ir.mrpc.hotshare.host.BleState
import ir.mrpc.hotshare.host.HostService
import kotlinx.coroutines.delay

/** What the phone itself says right now (used before sharing has started). */
private class PreStatus(val hotspot: Boolean, val vpn: Boolean, val ble: BleState, val lan: Boolean = false)

private fun preBle(ctx: android.content.Context): BleState = when {
    !Net.bleAdvertiseSupported(ctx) -> BleState.UNSUPPORTED
    !Perms.has(ctx, Perms.bleHost()) -> BleState.NO_PERMISSION
    !Net.bluetoothOn(ctx) -> BleState.BT_OFF
    else -> BleState.ON
}

private enum class Level { OK, WARN, INFO }

@Composable
fun HostScreen(nav: Nav, actions: Actions) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val info by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val pre by produceState(PreStatus(false, false, BleState.BT_OFF)) {
        while (true) {
            value = PreStatus(Net.hotspotIp() != null, Net.isVpnActive(ctx), preBle(ctx), Net.wifiIp(ctx) != null)
            delay(1200)
        }
    }
    LaunchedEffect(Unit) {
        delay(600)
        if (Prefs.autoStart && !HostService.state.value.running && Net.hotspotIp() != null && !Connector.isBusy()) actions.startHost()
    }

    val receivingOwn = flow is ConnFlow.Done || flow is ConnFlow.Working || flow is ConnFlow.NeedWifi
    val hotspotOk = info.ap != ApMode.NONE || (!info.running && pre.hotspot)
    // no hotspot, but the phone is on a Wi-Fi: sharing over that Wi-Fi works too (a computer / phone on the same Wi-Fi)
    val lanOk = !hotspotOk && (if (info.running) info.lanIp != null else pre.lan)
    val vpnOk = !receivingOwn && (if (info.running) info.vpn else pre.vpn)
    val ble = if (info.running) info.bleState else pre.ble

    var askScope by remember { mutableStateOf(false) }
    if (askScope) ScopeDialog(
        onPick = { scope, dontAsk -> Prefs.shareScope = scope; Prefs.askScope = !dontAsk; Prefs.save(); askScope = false; actions.startHost() },
        onCancel = { askScope = false }
    )
    var showAp by remember { mutableStateOf(false) }
    if (showAp) HotspotDetailsSheet(Prefs.apSsid, Prefs.apPsk, { a, b -> Prefs.apSsid = a; Prefs.apPsk = b; Prefs.save(); showAp = false }, { showAp = false })

    // rememberSaveable: coming back from the monitor (or any page opened from here) must land on the same tab
    var tab by rememberSaveable { mutableStateOf("qr") }

    // announce a newly connected phone at the very top, whatever tab is open
    val seen = remember { mutableSetOf<String>().apply { addAll(HostService.state.value.devices.map { it.ip }) } }
    var joined by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(info.devices) {
        seen.retainAll(info.devices.map { it.ip }.toSet())
        // only phones that are really connected (not those still waiting for approval)
        val fresh = info.devices.filter { !it.pending }.firstOrNull { seen.add(it.ip) }
        if (fresh != null) { joined = fresh.name; delay(4500); joined = null }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(s.hostTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LinksCard(info.running, info.lanIp, info.btPsm, hotspotOk || info.ap != ApMode.NONE, info.ap == ApMode.LOCAL, ctx)
            if (Prefs.shareScope == "vpn" && !vpnOk && !receivingOwn)
                Text(s.scopeVpnWaiting, color = hs.warnText, fontSize = 13.sp, lineHeight = 21.sp)
            if (!info.running) {
                // before sharing: only what has to be ready
                StatusTab(false, info.error, ble, hotspotOk, lanOk, vpnOk, receivingOwn, info.ap, info.apFailed, ctx, actions, info.ssid, { showAp = true })
            } else {
                if (joined != null) GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(24.dp))
                        Text(s.deviceJoined(joined ?: ""), color = hs.okText, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                }
                // lost the network while sharing: show what to fix
                if (!hotspotOk && !lanOk) StatusTab(true, info.error, ble, hotspotOk, lanOk, vpnOk, receivingOwn, info.ap, info.apFailed, ctx, actions, info.ssid, { showAp = true })
                else if (!vpnOk) Text(s.vpnNote, color = hs.warnText, fontSize = 13.sp, lineHeight = 21.sp)
                // QR, code and devices are three separate pages, never mixed
                val tabs = listOf(
                    "qr" to s.tabQr,
                    "code" to s.tabCode,
                    "devices" to (s.tabDevices + if (info.clients > 0) " (${s.n(info.clients)})" else "")
                )
                Segmented(tabs, tab) { tab = it }
                when (tab) {
                    "qr" -> QrTab()
                    "code" -> CodeTab(actions)
                    else -> DevicesTab(true) { nav.go(Screen.MONITOR) }
                }
            }
        }

        // start / stop is always in reach
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp, top = 4.dp)) {
            if (info.running) GhostButton(s.stopShare, { actions.stopHost() }, Modifier.fillMaxWidth(), Icons.Rounded.PowerSettingsNew, hs.errText)
            else GradientButton(s.startShare, { if (Prefs.askScope) askScope = true else actions.startHost() }, Modifier, Icons.Rounded.PlayArrow, enabled = !receivingOwn)
        }
    }
}

/* ───────────── Tab 1: setup / status ───────────── */

@Composable
private fun StatusTab(
    running: Boolean, error: String?, ble: BleState, hotspotOk: Boolean, lanOk: Boolean, vpnOk: Boolean, receivingOwn: Boolean,
    ap: ApMode, apFailed: Boolean, ctx: android.content.Context, actions: Actions, ssid: String?, onEditAp: () -> Unit
) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val hasWifi = Net.hasWifiHardware(ctx)

    if (error != null) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Rose, modifier = Modifier.size(26.dp))
                Text(s.hostPortBusy, color = hs.errText, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            // Hotspot
            CheckItem(
                Icons.Rounded.WifiTethering, s.stepNetwork,
                when {
                    !hasWifi -> s.noWifiHw
                    ap == ApMode.LOCAL -> s.hotspotAuto
                    hotspotOk -> s.hotspotSystem
                    lanOk -> s.shareOverWifi
                    running && !apFailed && Prefs.autoHotspot -> s.hotspotWaiting
                    else -> s.hotspotOff
                },
                when { !hasWifi -> Level.INFO; hotspotOk || lanOk -> Level.OK; else -> Level.WARN },
                s.openHotspot, { Net.openHotspotSettings(ctx) }
            )
            // secure connection
            CheckItem(
                Icons.Rounded.VpnKey, s.stepVpn,
                when { receivingOwn -> s.ownVpnBusy; vpnOk -> s.vpnOn; else -> s.vpnOff },
                if (vpnOk) Level.OK else Level.WARN,
                if (receivingOwn) s.disconnect else s.fixOpen,
                { if (receivingOwn) Connector.disconnect() else Net.openVpnSettings(ctx) }
            )
            // Bluetooth visibility: each situation has its own wording and its own fix button
            when (ble) {
                BleState.UNSUPPORTED -> CheckItem(Icons.Rounded.Visibility, s.stepVisible, s.bleUnsupportedShort, Level.INFO, null, null, note = s.bleUnsupported)
                BleState.NO_PERMISSION -> CheckItem(Icons.Rounded.Visibility, s.stepVisible, s.bleNoPerm, Level.WARN, s.fixGrant, { actions.requestPerms(Perms.bleHost()) {} })
                BleState.BT_OFF -> CheckItem(Icons.Rounded.Visibility, s.stepVisible, s.bleOffState, Level.WARN, s.fixTurnOn, { actions.enableBluetooth() })
                BleState.STARTING -> CheckItem(Icons.Rounded.Visibility, s.stepVisible, s.bleStarting, Level.WARN, null, null)
                BleState.ON -> CheckItem(Icons.Rounded.Visibility, s.stepVisible, s.visibleOn, Level.OK, null, null)
            }
        }
    }

    // one short hint at a time
    when {
        !vpnOk && !receivingOwn -> Text(s.vpnNote, color = hs.warnText, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 6.dp))
        !hotspotOk && !lanOk && hasWifi && (!Prefs.autoHotspot || apFailed) ->
            Text(s.hotspotNote, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }

    // hotspot name + password: the receiver is shown this name and can join automatically
    val name = ssid ?: Prefs.apSsid.takeIf { it.isNotEmpty() }
    if (lanOk) {
        Text(s.shareOverWifiNote, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
    if (ap != ApMode.LOCAL && !lanOk) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBubble(Icons.Rounded.Wifi, if (name != null) Mint else Amber, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(s.hostHotspotName, color = hs.sub, fontSize = 12.sp)
                        Text(name ?: s.hostHotspotNotSet, color = hs.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Box(
                        Modifier.pressable { onEditAp() }.clip(CircleShape).background(hs.brand).padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(s.hostHotspotEdit, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                if (name == null || Prefs.apPsk.isEmpty()) Text(s.hostHotspotHint, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
            }
        }
    }
}

/* ───────────── Tab 2: QR ───────────── */

@Composable
private fun QrTab() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val info by HostService.state.collectAsState()
    val offer = remember(info.ip, info.ssid, info.psk, Prefs.code, Prefs.apSsid, Prefs.apPsk) { HostService.currentOffer(ctx) }

    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val me = offer.name.orEmpty()
            Box(Modifier.size(56.dp).clip(CircleShape).background(Cyan.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Text(me.take(1).uppercase(), color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Text(me, color = hs.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            offer.ssid?.let { Text("${s.wifiNetwork}: $it", color = hs.text, fontSize = 14.sp, textAlign = TextAlign.Center) }
            offer.psk?.let { Text("${s.wifiPassword}: $it", color = hs.sub, fontSize = 13.sp) }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(16.dp)) {
                QrCodeView(Pairing.toUri(offer), Modifier.size(240.dp)) { BrandMark(30.dp) }
            }
            Text(s.scanHint, color = hs.sub, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/* ───────────── Tab: code ───────────── */

@Composable
private fun CodeTab(actions: Actions) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val info by HostService.state.collectAsState()
    var copied by remember { mutableStateOf("") }
    LaunchedEffect(copied) { if (copied.isNotEmpty()) { delay(1500); copied = "" } }

    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(s.codeLabel, color = hs.sub, fontSize = 13.sp)
            DigitBoxes(Prefs.code, boxWidth = 30.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton(if (copied == "code") s.copied else s.copy, { clip.setText(AnnotatedString(Prefs.code)); copied = "code" }, Modifier.weight(1f))
                GhostButton(s.newCode, {
                    Prefs.newCode()
                    // the running server still has the old password: restart it so QR, code and server agree
                    actions.startHost(); Toast.makeText(ctx, s.codeRegeneratedRestart, Toast.LENGTH_LONG).show()
                }, Modifier.weight(1f))
            }
        }
    }
    info.ip?.let { ip ->
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.myIp, color = hs.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(s.digits(ip), color = hs.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    GhostButton(
        if (copied == "link") s.copied else s.copyLink,
        { clip.setText(AnnotatedString(Pairing.toUri(HostService.currentOffer(ctx)))); copied = "link" },
        Modifier.fillMaxWidth(), Icons.Rounded.Link
    )
}

/* ───────────── Tab 3: devices + traffic ───────────── */

@Composable
private fun DevicesTab(running: Boolean, onMonitor: () -> Unit = {}) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val info by HostService.state.collectAsState()

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(Icons.Rounded.People, s.devices, s.n(info.clients), Modifier.weight(1f))
        StatTile(Icons.Rounded.ArrowUpward, s.upload, formatBytes(info.up), Modifier.weight(1f))
        StatTile(Icons.Rounded.ArrowDownward, s.download, formatBytes(info.down), Modifier.weight(1f))
    }

    val hist = remember { mutableStateListOf<Long>() }
    LaunchedEffect(info.devices) {
        hist.add(info.devices.sumOf { it.downBps })
        while (hist.size > 60) hist.removeAt(0)
    }
    if (running) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${s.speedNow}: ${formatSpeed(info.devices.sumOf { it.downBps })}", color = hs.sub, fontSize = 12.sp)
                SpeedChart(hist)
            }
        }
        if (info.hot) Text(s.deviceHot, color = Amber, fontSize = 12.sp, lineHeight = 19.sp)
    }

    MonitorEntry(onMonitor)

    if (!running || info.devices.isEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                if (running) s.waitingDevices else s.qrAfterStart, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    } else {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                info.devices.forEachIndexed { i, d ->
                    if (i > 0) Divider()
                    DeviceCard(d)
                }
            }
        }
    }
}

@Composable
private fun CheckItem(
    icon: ImageVector, title: String, value: String, level: Level,
    actionLabel: String? = null, onAction: (() -> Unit)? = null, note: String? = null
) {
    val hs = LocalHs.current
    val target = when (level) { Level.OK -> Mint; Level.WARN -> Amber; Level.INFO -> Cyan }
    val c by animateColorAsState(target, tween(400), label = "ck")
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBubble(icon, c, 42.dp)
            Column(Modifier.weight(1f)) {
                Text(title, color = hs.sub, fontSize = 12.sp)
                Text(value, color = hs.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            }
            if (level == Level.WARN && actionLabel != null && onAction != null) {
                Box(
                    Modifier.widthIn(min = 76.dp, max = 130.dp).pressable(onClick = onAction).clip(CircleShape).background(hs.brand).padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(actionLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center) }
            } else {
                Icon(
                    when (level) { Level.OK -> Icons.Rounded.CheckCircle; Level.WARN -> Icons.Rounded.ErrorOutline; Level.INFO -> Icons.Rounded.Info },
                    null, tint = c, modifier = Modifier.size(24.dp)
                )
            }
        }
        if (note != null) Text(note, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 56.dp))
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    val hs = LocalHs.current
    GlassCard(modifier, radius = 20.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(18.dp))
            Text(value, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
            Text(label, color = hs.sub, fontSize = 12.sp)
        }
    }
}


/* ───────────── what to share ───────────── */

@Composable
private fun ScopeDialog(onPick: (String, Boolean) -> Unit, onCancel: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    var dontAsk by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        containerColor = hs.bg2,
        title = { Text(s.scopeTitle, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScopeChoice(s.scopeBoth, s.scopeBothDesc) { onPick("all", dontAsk) }
                ScopeChoice(s.scopeVpn, s.scopeVpnDesc) { onPick("vpn", dontAsk) }
                Row(Modifier.pressable { dontAsk = !dontAsk }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(dontAsk, { dontAsk = it })
                    Text(s.scopeDontAsk, color = hs.sub, fontSize = 13.sp)
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onCancel) { Text(s.cancel) } }
    )
}

@Composable
private fun ScopeChoice(title: String, desc: String, onClick: () -> Unit) {
    val hs = LocalHs.current
    Column(
        Modifier.fillMaxWidth().pressable(onClick = onClick).clip(RoundedCornerShape(14.dp)).background(hs.bg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(desc, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
    }
}

/* ───────────── the four ways to connect, best first ───────────── */

@Composable
private fun LinksCard(running: Boolean, lanIp: String?, btPsm: Int?, hotspotOn: Boolean, hotspotAuto: Boolean, ctx: android.content.Context) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val btOn by produceState(Net.bluetoothOn(ctx)) { while (true) { value = Net.bluetoothOn(ctx); delay(1200) } }
    val usb by produceState(Net.usbTetherActive()) { while (true) { value = Net.usbTetherActive(); delay(1500) } }
    val wifi = lanIp != null || (!running && Net.wifiIp(ctx) != null)
    val btHw = Net.hasBluetoothHardware(ctx)
    val btData = ir.mrpc.hotshare.ble.BtLinkProto.supported() && btHw
    val btReady = btData && btOn && Perms.has(ctx, Perms.bleHost())
    // the first ready one is the one the receiver will use when it can
    val best = when { wifi -> 1; btReady -> 2; hotspotOn -> 3; usb -> 4; else -> 0 }

    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(s.linksTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            LinkRow(Icons.Rounded.Wifi, s.linkWifiName, if (wifi) s.linkWifiOn else s.linkWifiOff, wifi, best == 1)
            LinkRow(Icons.Rounded.Bluetooth, s.linkBtName, when { !btData -> s.linkBtNo; btReady -> s.linkBtOn; else -> s.linkBtOff }, btReady, best == 2,
                if (btData && !btOn) s.btTurnOn else null) { Net.openBluetoothSettings(ctx) }
            LinkRow(Icons.Rounded.WifiTethering, s.linkHotspotName, when { hotspotOn -> s.linkHotspotOn; Prefs.autoHotspot && !wifi && btPsm == null -> s.linkHotspotAuto; else -> s.linkHotspotOff }, hotspotOn, best == 3,
                if (!hotspotOn && running) s.makeHotspot else null) { HostService.requestHotspot() }
            LinkRow(Icons.Rounded.Usb, s.linkUsbName, if (usb) s.linkUsbOn else s.linkUsbOff, usb, best == 4)
            Text(s.linksHint, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, text: String, ok: Boolean, best: Boolean, actionLabel: String? = null, onAction: () -> Unit = {}) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBubble(icon, if (ok) Mint else Amber, 38.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (best) Text(s.linkBest, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(Mint).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Text(text, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
            if (actionLabel != null) Text(actionLabel, color = Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.pressable(onClick = onAction).padding(vertical = 4.dp))
        }
    }
}
