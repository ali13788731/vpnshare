package ir.mrpc.hotshare.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Net
import kotlinx.coroutines.delay

/**
 * Shown after sharing stops: whatever is still on, with one button each. Android does not let any app switch off
 * Wi-Fi, the system hotspot or another app's secure connection, so these open the right system page. The list updates live.
 */
@Composable
fun TurnOffSheet(onDone: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val on by produceState(listOf(false, false, false, false)) {
        while (true) {
            value = listOf(Net.hotspotIp() != null, Net.bluetoothOn(ctx), Net.wifiEnabled(ctx), Net.isVpnActive(ctx))
            delay(1000)
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = hs.bg2,
        title = { Text(s.stoppedTitle, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (on.any { it }) s.stoppedStillOn else s.stoppedAllOff, fontSize = 13.sp, lineHeight = 20.sp)
                if (on[0]) GhostButton(s.offHotspot, { Net.openHotspotSettings(ctx) }, Modifier.fillMaxWidth())
                if (on[1]) GhostButton(s.offBluetooth, { Net.openBluetoothSettings(ctx) }, Modifier.fillMaxWidth())
                if (on[2]) GhostButton(s.offWifi, { Net.openWifiPanel(ctx) }, Modifier.fillMaxWidth())
                if (on[3]) GhostButton(s.offVpn, { Net.openVpnSettings(ctx) }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(s.done) } }
    )
}
