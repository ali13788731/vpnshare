package ir.mrpc.hotshare.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.host.ClientInfo
import ir.mrpc.hotshare.host.DeviceRule
import ir.mrpc.hotshare.host.HostService

private val SPEEDS = listOf(0L, 256_000L, 1_000_000L, 3_000_000L)
private val QUOTAS = listOf(0L, 500L shl 20, 1L shl 30, 5L shl 30)

fun formatSpeed(bps: Long): String = when {
    bps >= 1L shl 20 -> String.format("%.1f MB/s", bps / (1L shl 20).toDouble())
    bps >= 1L shl 10 -> String.format("%.0f KB/s", bps / (1L shl 10).toDouble())
    else -> "$bps B/s"
}

/** One connected device: live speed, usage, latency and the real controls (they act on the running engine). */
@Composable
fun DeviceCard(d: ClientInfo) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val rule = DeviceRule(d.limitBps, d.quota, d.highPriority, d.blocked)
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(hs.brand), contentAlignment = Alignment.Center) {
                Text(d.name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(d.name, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                Text("${d.ip} · ${s.connectedFor(((now - d.since) / 60_000).toInt())}", color = hs.sub, fontSize = 12.sp, maxLines = 1)
            }
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (d.blocked || d.overQuota) Rose else if (d.pending) Amber else Mint))
        }
        if (d.pending) Text(s.waitingApproval, color = Amber, fontSize = 12.sp)
        if (d.overQuota) Text(s.overQuotaLabel, color = Rose, fontSize = 12.sp)
        Text(
            "↓ ${formatSpeed(d.downBps)}   ↑ ${formatSpeed(d.upBps)}   ·   ${formatBytes(d.up + d.down)}   ·   ${s.pingLabel(d.latencyMs)}",
            color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(s.disconnectDevice, { HostService.kick(d.id) }, Modifier.weight(1f))
            GhostButton(
                if (d.blocked) s.unblockDevice else s.blockDevice,
                { HostService.setRule(d.id, rule.copy(blocked = !d.blocked)); if (!d.blocked) HostService.kick(d.id) },
                Modifier.weight(1f), tint = Rose
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(s.speedLimitLabel(d.limitBps), {
                val next = SPEEDS[(SPEEDS.indexOf(d.limitBps).coerceAtLeast(0) + 1) % SPEEDS.size]
                HostService.setRule(d.id, rule.copy(limitBps = next))
            }, Modifier.weight(1f))
            GhostButton(s.dataLimitLabel(d.quota), {
                val next = QUOTAS[(QUOTAS.indexOf(d.quota).coerceAtLeast(0) + 1) % QUOTAS.size]
                HostService.setRule(d.id, rule.copy(quota = next))
            }, Modifier.weight(1f))
        }
        GhostButton(
            if (d.highPriority) s.priorityHigh else s.priorityNormal,
            { HostService.setRule(d.id, rule.copy(highPriority = !d.highPriority)) },
            Modifier.fillMaxWidth(), tint = if (d.highPriority) Mint else hs.text
        )
    }
}

/** Live download speed of all devices together (last ~60 samples). */
@Composable
fun SpeedChart(history: List<Long>, modifier: Modifier = Modifier) {
    val hs = LocalHs.current
    Canvas(modifier.fillMaxWidth().height(72.dp)) {
        if (history.size < 2) return@Canvas
        val max = maxOf(history.max(), 4096L).toFloat()
        val p = Path()
        history.forEachIndexed { i, v ->
            val x = size.width * i / 59f
            val y = size.height - size.height * (v / max) * 0.95f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, Cyan, style = Stroke(width = 4f))
    }
}
