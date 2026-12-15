package ir.mrpc.hotshare.ui

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.ble.BleScanner
import ir.mrpc.hotshare.client.ConnFlow
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.core.LanScanner
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.host.HostService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// fixed places on the radar, as fractions of its size
private val SPOTS = listOf(0.22f to 0.24f, 0.74f to 0.22f, 0.16f to 0.66f, 0.78f to 0.68f, 0.48f to 0.08f, 0.46f to 0.78f)

/**
 * Get secure connection. First the radar finds everyone by itself (Bluetooth for phones, the network for computers and phones).
 * Under it, for when that did not work: QR and code, two separate buttons.
 */
@Composable
fun ReceiveScreen(nav: Nav, actions: Actions, onCode: (String?, String?) -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current

    val hasBle = remember { Net.hasBluetoothHardware(ctx) }
    val hasCamera = remember { ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var hasPerm by remember { mutableStateOf(Perms.has(ctx, Perms.bleClient())) }
    val btOn by produceState(Net.bluetoothOn(ctx)) { while (true) { value = Net.bluetoothOn(ctx); delay(1200) } }
    val wifiOn by produceState(Net.wifiEnabled(ctx)) { while (true) { value = Net.wifiEnabled(ctx); delay(1500) } }
    val host by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val blocked = host.running                       // this phone is sharing: it can't also receive
    val connected = flow is ConnFlow.Done
    val idle = !blocked && !connected
    val canBle = hasBle && hasPerm && btOn && idle

    val scanner = remember { BleScanner(ctx.applicationContext) }
    val phones by scanner.devices.collectAsState()
    val lan by produceState(emptyList<LanScanner.Peer>(), idle) {
        while (idle) { value = withContext(Dispatchers.IO) { LanScanner.scan() }; delay(1800) }
        value = emptyList()
    }
    // One entry per device: a phone heard over Bluetooth AND on the network is the same phone (matched by its id, or by name).
    val seen = remember(phones, lan, canBle) { mergePeers(if (canBle) phones else emptyList(), lan) }
    val empty = seen.isEmpty()
    var longWait by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }

    // the app asks by itself: permission first, then Android's own "turn on Bluetooth?" prompt
    LaunchedEffect(Unit) {
        delay(400)
        if (!hasBle || Prefs.rxMethod != "bt") return@LaunchedEffect
        if (!hasPerm) actions.requestPerms(Perms.bleClient()) { ok ->
            hasPerm = ok
            if (ok && !Net.bluetoothOn(ctx)) actions.enableBluetooth()
        } else if (!Net.bluetoothOn(ctx)) actions.enableBluetooth()
    }
    LaunchedEffect(canBle) { if (canBle) scanner.start() else scanner.stop() }
    LaunchedEffect(idle) { longWait = false; if (idle) { delay(9000); longWait = true } }
    LaunchedEffect(Unit) { while (true) { delay(1000); scanner.prune() } }
    DisposableEffect(Unit) { onDispose { scanner.stop() } }

    fun guarded(block: () -> Unit) {
        if (blocked) Toast.makeText(ctx, s.sharingBlocksReceive, Toast.LENGTH_LONG).show() else block()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(s.receiveTitle, onBack = nav.back)

        // radar
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(Cyan)) {
            val w = maxWidth
            val h = maxHeight
            val d = minOf(w, h)
            if (idle) PulseRings(Modifier.size(d).align(Alignment.Center), Color.White)
            Box(Modifier.align(Alignment.Center).size(76.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Smartphone, null, tint = Cyan, modifier = Modifier.size(36.dp))
            }
            seen.take(6).forEachIndexed { i, p ->
                val ble = p.ble
                val note = when {
                    ble != null && p.lan != null -> distanceLabel(s, ble.rssi) + " · " + s.onBtWifi
                    ble != null -> distanceLabel(s, ble.rssi) + " · " + s.onBt
                    else -> s.onNetwork
                }
                // Bluetooth first: it carries the approval and hands over every address (Wi-Fi, hotspot, Bluetooth link)
                Peer(w, h, i, p.name, note) {
                    guarded { if (ble != null) actions.connectDevice(ble, scanner.handle(ble.address)) else onCode(p.lan!!.ip, p.name) }
                }
            }
            Text(
                if (!idle) "" else if (!empty) s.tapToConnect else if (longWait) s.nothingFound else s.searching,
                color = Color.White, fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp)
            )
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // at most one thing in the way, with its fix
            when {
                connected -> Fix(s.connected, s.disconnect) { Connector.disconnect() }
                blocked -> Fix(s.sharingBlocksReceive, s.stopSharingBtn) { actions.stopHost() }
                !wifiOn && Prefs.rxMethod != "bt" -> Fix(s.wifiOffNote, s.turnOnWifi) { Net.openWifiPanel(ctx) }
                hasBle && !hasPerm && Prefs.rxMethod == "bt" -> Fix(s.permNearby, s.permGrant) { actions.requestPerms(Perms.bleClient()) { hasPerm = it } }
                hasBle && !btOn && Prefs.rxMethod == "bt" -> Fix(s.btOffNote, s.btTurnOn) { actions.enableBluetooth() }
            }
            Text(s.notConnectedTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasCamera) GhostButton(s.scanQr, { guarded { nav.go(Screen.SCAN) } }, Modifier.weight(1f), Icons.Rounded.QrCodeScanner)
                GhostButton(s.enterCode, { guarded { onCode(null, null) } }, Modifier.weight(1f), Icons.Rounded.Keyboard)
            }
            TextButton(onClick = { more = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(s.otherWays) }
        }
    }

    if (more) OtherWays(actions, { more = false }, ::guarded, onCode)
}

/** The rarely needed ways, kept out of sight: reconnect, a pasted link, a typed address. */
@Composable
private fun OtherWays(actions: Actions, close: () -> Unit, guarded: (() -> Unit) -> Unit, onCode: (String?, String?) -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var addr by remember { mutableStateOf(Prefs.computerIp) }
    val ip = Pairing.normalizeDigits(addr.trim())
    val ipOk = ip.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))
    AlertDialog(
        onDismissRequest = close,
        containerColor = hs.bg2,
        title = { Text(s.otherWays, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val last = Pairing.parse(Prefs.lastUri)
                if (last != null) GhostButton(s.reconnectTo(Prefs.lastName.ifEmpty { "…" }), { close(); guarded { actions.connectOffer(last) } }, Modifier.fillMaxWidth())
                GhostButton(s.pasteLink, {
                    guarded {
                        val o = Pairing.parse(clip.getText()?.text ?: "")
                        if (o == null) Toast.makeText(ctx, s.linkInvalid, Toast.LENGTH_SHORT).show() else { close(); actions.connectOffer(o) }
                    }
                }, Modifier.fillMaxWidth())
                OutlinedTextField(addr, { addr = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(s.senderIp) })
                GradientButton(s.enterCode, { Prefs.computerIp = ip; Prefs.save(); close(); guarded { onCode(ip, null) } }, enabled = ipOk)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(s.cancel) } }
    )
}

@Composable
private fun BoxWithConstraintsScope.Peer(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, index: Int, name: String, note: String, onClick: () -> Unit) {
    val (x, y) = SPOTS[index % SPOTS.size]
    Column(
        Modifier.align(Alignment.TopStart).offset(x = w * x - 44.dp + 22.dp, y = h * y - 20.dp).width(88.dp).pressable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Text(name.trim().take(1).uppercase(), color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(note, color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Fix(text: String, action: String, onClick: () -> Unit) {
    val hs = LocalHs.current
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = hs.text, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun distanceLabel(s: ir.mrpc.hotshare.core.Strings, rssi: Float) = when {
    rssi >= -60f -> s.distVeryNear
    rssi >= -75f -> s.distNear
    else -> s.distFar
}


private class Seen(val name: String, val ble: ir.mrpc.hotshare.ble.NearbyDevice?, val lan: LanScanner.Peer?)

private fun mergePeers(phones: List<ir.mrpc.hotshare.ble.NearbyDevice>, lan: List<LanScanner.Peer>): List<Seen> {
    val used = HashSet<String>()
    val out = ArrayList<Seen>()
    for (b in phones) {
        val l = lan.firstOrNull { it.ip !in used && ((it.id != null && b.shortId != null && it.id.lowercase().startsWith(b.shortId)) ||
            (it.id == null && ir.mrpc.hotshare.ble.BleProto.sameName(it.name, b.name))) }
        if (l != null) used.add(l.ip)
        out.add(Seen(b.name, b, l))
    }
    for (l in lan) if (l.ip !in used) out.add(Seen(l.name, null, l))
    return out
}
