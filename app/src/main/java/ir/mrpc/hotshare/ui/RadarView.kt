package ir.mrpc.hotshare.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** One device on the radar. [far] is 0 (right next to you) .. 1 (far away); it decides how close to the centre it sits. */
class RadarPeer(val key: String, val name: String, val note: String, val far: Float, val onClick: () -> Unit)

private val RadarDeep = Color(0xFF0A4BC0)
private val RadarMid = Color(0xFF1B7CF6)
private val RadarLight = Color(0xFF5AAEFF)

/**
 * Round radar: soft blue disc, four rings, a rotating light beam with a fading tail, waves that leave the centre,
 * and the found devices as bubbles that pop in at a distance matching their signal.
 * Fixed size square; the caller centres it.
 */
@Composable
fun RadarView(peers: List<RadarPeer>, active: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "radar")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "sweep")
    val wave by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "wave")
    val breathe by t.animateFloat(0.96f, 1.06f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val on = if (active) 1f else 0f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth, maxHeight)
        Box(Modifier.size(d)) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension / 2f
                // outer soft glow
                drawCircle(Brush.radialGradient(listOf(RadarMid.copy(alpha = 0.28f), Color.Transparent), c, r * 1.12f), r * 1.12f, c)
                // disc
                drawCircle(Brush.radialGradient(listOf(RadarLight, RadarMid, RadarDeep), c, r), r, c)
                // rings
                for (i in 1..4) drawCircle(Color.White.copy(alpha = if (i == 4) 0.38f else 0.16f), r * i / 4f, c, style = Stroke(if (i == 4) 3f else 1.6f))
                // cross hairs
                val hair = Color.White.copy(alpha = 0.10f)
                drawLine(hair, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.4f)
                drawLine(hair, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.4f)
                // waves
                if (active) for (k in 0 until 2) {
                    val q = (wave + k * 0.5f) % 1f
                    drawCircle(Color.White.copy(alpha = (1f - q) * 0.42f), r * (0.12f + 0.88f * q), c, style = Stroke(3f * (1f - q) + 1f))
                }
                // beam: a wedge that fades out behind its leading edge
                if (active) rotate(if (rtl) -sweep else sweep, c) {
                    drawCircle(
                        Brush.sweepGradient(
                            0.00f to Color.Transparent, 0.70f to Color.Transparent,
                            0.93f to Color.White.copy(alpha = 0.10f), 1.00f to Color.White.copy(alpha = 0.50f), center = c
                        ), r, c
                    )
                    drawLine(Color.White.copy(alpha = 0.85f), c, Offset(c.x + r, c.y), 3f)
                }
                // dark rim so the disc reads on a white screen too
                drawCircle(Color.White.copy(alpha = 0.55f), r, c, style = Stroke(2f))
            }

            // centre: this phone
            Box(
                Modifier.align(Alignment.Center).size(72.dp).graphicsLayer { scaleX = breathe * on + (1f - on); scaleY = scaleX }
                    .clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Smartphone, null, tint = Cyan, modifier = Modifier.size(34.dp)) }

            // devices
            peers.take(7).forEachIndexed { i, p ->
                val ang = Math.toRadians(((i * 137.5) + 28.0) % 360.0)
                val rf = (0.40f + 0.44f * p.far.coerceIn(0f, 1f)).coerceIn(0.40f, 0.84f)
                val tx by animateFloatAsState(cos(ang).toFloat() * rf, spring(0.7f, 90f), label = "px")
                val ty by animateFloatAsState(sin(ang).toFloat() * rf, spring(0.7f, 90f), label = "py")
                val pop by animateFloatAsState(1f, spring(0.45f, 260f), label = "pop")
                val half = d / 2
                Column(
                    Modifier.align(Alignment.TopStart).offset(x = half + half * tx - 40.dp, y = half + half * ty - 30.dp).width(80.dp)
                        .graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) }
                        .pressable(onClick = p.onClick),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val q = (wave * 1.6f + i * 0.23f) % 1f
                            drawCircle(Color.White.copy(alpha = (1f - q) * 0.55f), size.minDimension / 2f * (0.62f + 0.38f * q), style = Stroke(2.5f))
                        }
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                            Text(p.name.trim().take(1).uppercase(), color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text(p.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.drawBehind { drawRoundRect(Color.Black.copy(alpha = 0.22f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f)) }.padding(horizontal = 6.dp, vertical = 1.dp))
                    Text(p.note, color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
