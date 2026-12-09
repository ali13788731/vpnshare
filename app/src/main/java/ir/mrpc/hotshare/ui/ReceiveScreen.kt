package ir.mrpc.hotshare.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardType
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.core.Prefs
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import android.widget.Toast
import ir.mrpc.hotshare.client.ConnFlow
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.host.HostService
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.ble.BleScanner
import ir.mrpc.hotshare.ble.NearbyDevice
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Perms
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Get VPN: two clearly separate modes. "Phone" = Bluetooth radar / QR / code (needs a phone nearby),
 * "Computer" = QR / code / link from HotShare on a computer (found automatically on the same Wi-Fi).
 */
@Composable
fun ReceiveScreen(nav: Nav, actions: Actions, onCode: () -> Unit) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxSize()) {
        TopBar(s.receiveHeader, onBack = nav.back)
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp)) {
            Segmented(listOf("phone" to s.peerPhone, "computer" to s.peerComputer), Prefs.peerMode) { Prefs.peerMode = it; Prefs.save() }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (Prefs.peerMode == "computer") ComputerPanel(nav, actions, onCode) else PhoneRadarPanel(nav, actions, onCode)
        }
    }
}

@Composable
private fun PhoneRadarPanel(nav: Nav, actions: Actions, onCode: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val myName = remember { Net.deviceName(ctx) }

    val hasBle = remember { Net.hasBluetoothHardware(ctx) }
    var hasPerm by remember { mutableStateOf(Perms.has(ctx, Perms.bleClient())) }
    val btOn by produceState(Net.bluetoothOn(ctx)) { while (true) { value = Net.bluetoothOn(ctx); delay(1200) } }
    val wifiOn by produceState(Net.wifiEnabled(ctx)) { while (true) { value = Net.wifiEnabled(ctx); delay(1500) } }
    val host by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val blocked = host.running                       // this phone is sharing: it can't also receive
    val alreadyConnected = flow is ConnFlow.Done
    val canScan = hasBle && hasPerm && btOn && !blocked && !alreadyConnected

    val scanner = remember { BleScanner(ctx.applicationContext) }
    val devices by scanner.devices.collectAsState()
    var longWait by remember { mutableStateOf(false) }

    // the app asks by itself: permission first, then Android's own "turn on Bluetooth?" prompt
    LaunchedEffect(Unit) {
        delay(400)
        if (!hasBle) return@LaunchedEffect
        if (!hasPerm) {
            actions.requestPerms(Perms.bleClient()) { ok ->
                hasPerm = ok
                if (ok && !Net.bluetoothOn(ctx)) actions.enableBluetooth()
            }
        } else if (!Net.bluetoothOn(ctx)) actions.enableBluetooth()
    }

    LaunchedEffect(canScan) {
        if (canScan) {
            scanner.start()
            longWait = false
            delay(9000)
            longWait = true
        } else scanner.stop()
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); scanner.prune() } }
    DisposableEffect(Unit) { onDispose { scanner.stop() } }

    // every phone keeps its own place on the radar; plain map (not Compose state) because it is filled while composing
    val slots = remember { HashMap<String, Int>() }
    devices.forEach { if (!slots.containsKey(it.address)) slots[it.address] = slots.size }
    val nearest = devices.firstOrNull()

    fun guarded(block: () -> Unit) {
        if (blocked) Toast.makeText(ctx, s.sharingBlocksReceive, Toast.LENGTH_LONG).show() else block()
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().appear(0)) {
            val boxW = maxWidth; val boxH = maxHeight
            val radarSize = minOf(boxW, boxH) - 12.dp
            val density = androidx.compose.ui.platform.LocalDensity.current
            val maxR = with(density) { (radarSize / 2).toPx() }
            val halfB = with(density) { 48.dp.toPx() }
            val limX = with(density) { (boxW / 2).toPx() } - halfB - 4f
            val limY = with(density) { (boxH / 2).toPx() } - halfB - 4f

            // slow drift so phones visibly move around and don't sit on fixed spots
            val orbit = rememberInfiniteTransition(label = "orbit")
            val drift by orbit.animateFloat(0f, 360f, infiniteRepeatable(tween(40000, easing = LinearEasing)), label = "drift")

            // radar
            Box(Modifier.align(Alignment.Center).size(radarSize), contentAlignment = Alignment.Center) {
                RadarCanvas(Modifier.fillMaxSize(), scanning = canScan)
                OrbitRings(Modifier.size(radarSize * 0.5f), speed = 1.2f)
                // my name, big
                Box(
                    Modifier.size(radarSize * 0.38f).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Cyan.copy(alpha = 0.28f), Violet.copy(alpha = 0.28f))))
                        .border(2.dp, hs.brand, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        myName, color = hs.text, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // nearby devices: distance from the centre follows the signal strength and updates live
            if (canScan) devices.take(6).forEach { d ->
                val slot = slots[d.address] ?: 0
                val isNearest = d.address == nearest?.address
                key(d.address) {
                    val frac by animateFloatAsState(((-d.rssi - 45f) / 45f).coerceIn(0f, 1f), tween(900), label = "frac")
                    Box(
                        Modifier.size(96.dp).offset {
                            val r = maxR * (0.50f + 0.40f * frac)
                            val ang = Math.toRadians(slot * 137.5 + 25.0) + 0.45 * sin(Math.toRadians((drift + slot * 70.0)))
                            val dx = (cos(ang) * r).toFloat().coerceIn(-limX, limX)
                            val dy = (sin(ang) * r).toFloat().coerceIn(-limY, limY)
                            IntOffset(((boxW.toPx() / 2) + dx - halfB).roundToInt(), ((boxH.toPx() / 2) + dy - halfB).roundToInt())
                        }.appear(0),
                        contentAlignment = Alignment.Center
                    ) {
                        DeviceBubble(d, isNearest, distanceLabel(s, d.rssi)) { guarded { actions.connectDevice(d, scanner.handle(d.address)) } }
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                alreadyConnected -> InfoCard(s.connected + " — " + s.connectedKeepsRunning, s.disconnect, Icons.Rounded.CheckCircle) { Connector.disconnect() }
                blocked -> InfoCard(s.sharingBlocksReceive, s.stopSharingBtn, Icons.Rounded.Share) { actions.stopHost() }
                !hasBle -> NoteCard(s.noBleReceive)
                !hasPerm -> InfoCard(s.permNearby, s.permGrant) { actions.requestPerms(Perms.bleClient()) { hasPerm = it } }
                !btOn -> InfoCard(s.btOffNote, s.btTurnOn) { actions.enableBluetooth() }
                !wifiOn -> InfoCard(s.wifiOffNote, s.turnOnWifi, Icons.Rounded.Wifi) { Net.openWifiPanel(ctx) }
                nearest != null -> {
                    AnimatedVisibility(true, enter = fadeIn() + slideInVertically { it / 2 }) {
                        GlassCard(Modifier.fillMaxWidth(), onClick = { actions.connectDevice(nearest, scanner.handle(nearest.address)) }) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Avatar(nearest.name, 52.dp, true)
                                Column(Modifier.weight(1f)) {
                                    Text(s.nearest, color = hs.okText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(nearest.name, color = hs.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.tapToConnect, color = hs.sub, fontSize = 12.sp)
                                }
                                Box(Modifier.clip(CircleShape).background(hs.brand).padding(horizontal = 18.dp, vertical = 10.dp)) {
                                    Text(s.connectNow, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
                else -> Text(
                    if (longWait) s.nothingFound else s.searching,
                    color = if (longWait) hs.warnText else hs.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
            val hint = (longWait && nearest == null) || !hasBle
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(s.scanQr, { guarded { nav.go(Screen.SCAN) } }, Modifier.weight(1f), Icons.Rounded.QrCodeScanner, if (hint) Cyan else hs.text)
                GhostButton(s.enterCode, { guarded(onCode) }, Modifier.weight(1f), Icons.Rounded.Keyboard, if (hint) Cyan else hs.text)
            }
        }
    }
}

private fun distanceLabel(s: ir.mrpc.hotshare.core.Strings, rssi: Float) = when {
    rssi >= -60f -> s.distVeryNear
    rssi >= -75f -> s.distNear
    else -> s.distFar
}

@Composable
private fun NoteCard(text: String) {
    val hs = LocalHs.current
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBubble(Icons.Rounded.Bluetooth, Amber, 40.dp)
            Text(text, color = hs.text, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun InfoCard(text: String, action: String, icon: ImageVector = Icons.Rounded.Bluetooth, onClick: () -> Unit) {
    val hs = LocalHs.current
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBubble(icon, Cyan, 40.dp)
                Text(text, color = hs.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            }
            GradientButton(action, onClick)
        }
    }
}

@Composable
private fun Avatar(name: String, size: androidx.compose.ui.unit.Dp, glow: Boolean) {
    val hs = LocalHs.current
    Box(
        Modifier.size(size).clip(CircleShape).background(if (glow) hs.brand else Brush.linearGradient(listOf(Violet, Cyan))),
        contentAlignment = Alignment.Center
    ) {
        Text(name.trim().take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun DeviceBubble(d: NearbyDevice, nearest: Boolean, distance: String, onClick: () -> Unit) {
    val hs = LocalHs.current
    val t = rememberInfiniteTransition(label = "float")
    val f by t.animateFloat(-4f, 4f, infiniteRepeatable(tween(2200 + (d.address.hashCode() and 511), easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "f")
    Column(
        Modifier.graphicsLayer { translationY = f }.pressable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (nearest) PulseRings(Modifier.size(92.dp), Mint, rings = 2, periodMs = 2200)
            Avatar(d.name, if (nearest) 62.dp else 50.dp, nearest)
        }
        Text(d.name, color = hs.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 90.dp))
        Text(distance, color = hs.sub, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun RadarCanvas(modifier: Modifier, scanning: Boolean) {
    val t = rememberInfiniteTransition(label = "radar")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "sweep")
    val rings by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3800, easing = LinearEasing)), label = "rings")
    val dash by t.animateFloat(0f, 360f, infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "dash")
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val R = size.minDimension / 2f
        // dashed orbits
        listOf(0.55f, 0.78f, 0.98f).forEachIndexed { i, f ->
            rotate(if (i % 2 == 0) dash else -dash, c) {
                drawCircle(Color.White.copy(alpha = 0.16f), R * f, c, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 16f))))
            }
        }
        if (scanning) {
            // expanding ripples
            repeat(3) { i ->
                val q = (rings + i / 3f) % 1f
                drawCircle(Cyan.copy(alpha = (1f - q) * 0.30f), R * (0.2f + 0.8f * q), c, style = Stroke(3f))
            }
            // sweep
            rotate(sweep, c) {
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, Cyan.copy(alpha = 0.0f), Cyan.copy(alpha = 0.35f)), c),
                    -70f, 70f, true, Offset(c.x - R, c.y - R), Size(R * 2, R * 2)
                )
            }
        }
    }
}

@Composable
private fun ComputerPanel(nav: Nav, actions: Actions, onCode: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val host by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val wifiOn by produceState(Net.wifiEnabled(ctx)) { while (true) { value = Net.wifiEnabled(ctx); delay(1500) } }
    var addr by remember { mutableStateOf(Prefs.computerIp) }
    val blocked = host.running
    val connected = flow is ConnFlow.Done

    fun guarded(block: () -> Unit) {
        if (blocked) Toast.makeText(ctx, s.sharingBlocksReceive, Toast.LENGTH_LONG).show() else block()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(120.dp).appear(0), contentAlignment = Alignment.Center) {
            PulseRings(Modifier.size(120.dp), Violet, rings = 2, periodMs = 4200)
            OrbitRings(Modifier.size(92.dp), speed = 1f)
            Box(Modifier.size(54.dp).clip(CircleShape).background(hs.brand), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Computer, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        Text(s.compTitle, color = hs.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(s.compIntro, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        // one banner at a time: what is in the way, or the one-tap reconnect
        when {
            connected -> InfoCard(s.connected + " — " + s.connectedKeepsRunning, s.disconnect, Icons.Rounded.CheckCircle) { Connector.disconnect() }
            blocked -> InfoCard(s.sharingBlocksReceive, s.stopSharingBtn, Icons.Rounded.Share) { actions.stopHost() }
            !wifiOn -> InfoCard(s.wifiOffNote, s.turnOnWifi, Icons.Rounded.Wifi) { Net.openWifiPanel(ctx) }
            Prefs.lastUri.isNotEmpty() -> GlassCard(Modifier.fillMaxWidth(), onClick = {
                val o = Pairing.parse(Prefs.lastUri)
                if (o != null) actions.connectOffer(o)
            }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBubble(Icons.Rounded.History, Violet, 46.dp)
                    Column(Modifier.weight(1f)) {
                        Text(s.recentTitle, color = hs.sub, fontSize = 12.sp)
                        Text(s.reconnectTo(Prefs.lastName.ifEmpty { "…" }), color = hs.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.reconnectHint, color = hs.sub, fontSize = 12.sp)
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(s.compStep1, s.compStep2, s.compStep3, s.compStep4).forEachIndexed { i, text ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(hs.brand), contentAlignment = Alignment.Center) {
                            Text(s.n(i + 1), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(text, color = hs.text, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(s.scanQr, { guarded { nav.go(Screen.SCAN) } }, Modifier.weight(1f), Icons.Rounded.QrCodeScanner, Cyan)
            GhostButton(s.enterCode, { guarded(onCode) }, Modifier.weight(1f), Icons.Rounded.Keyboard, Cyan)
        }
        GhostButton(s.pasteLink, {
            guarded {
                val o = Pairing.parse(clip.getText()?.text ?: "")
                if (o == null) Toast.makeText(ctx, s.linkInvalid, Toast.LENGTH_SHORT).show() else actions.connectOffer(o)
            }
        }, Modifier.fillMaxWidth(), Icons.Rounded.ContentPaste)

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.compAddr, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                OutlinedTextField(
                    value = addr,
                    onValueChange = { addr = it; Prefs.computerIp = it.trim(); Prefs.save() },
                    singleLine = true,
                    placeholder = { Text("192.168.1.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(s.compAddrHint, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
            }
        }
    }
}
