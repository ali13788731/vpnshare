package ir.mrpc.hotshare.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Rotating gradient arcs + dashed rings: the circular animation used around names. */
@Composable
fun OrbitRings(modifier: Modifier = Modifier, speed: Float = 1f) {
    val t = rememberInfiniteTransition(label = "orbit")
    val r1 by t.animateFloat(0f, 360f, infiniteRepeatable(tween((2600 / speed).toInt(), easing = LinearEasing)), label = "r1")
    val r2 by t.animateFloat(360f, 0f, infiniteRepeatable(tween((4200 / speed).toInt(), easing = LinearEasing)), label = "r2")
    val r3 by t.animateFloat(0f, 360f, infiniteRepeatable(tween((7000 / speed).toInt(), easing = LinearEasing)), label = "r3")
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val R = size.minDimension / 2f
        fun ring(frac: Float, rot: Float, sweep: Float, w: Float, colors: List<Color>) {
            val d = R * frac * 2
            rotate(rot, c) {
                drawArc(
                    Brush.sweepGradient(colors, c), 0f, sweep, false,
                    Offset(c.x - d / 2, c.y - d / 2), Size(d, d), style = Stroke(w, cap = StrokeCap.Round)
                )
            }
        }
        ring(0.98f, r1, 120f, 6f, listOf(Color.Transparent, Cyan))
        ring(0.80f, r2, 200f, 4f, listOf(Color.Transparent, Cyan.copy(alpha = 0.6f)))
        ring(0.62f, r3, 90f, 3f, listOf(Color.Transparent, Cyan.copy(alpha = 0.4f)))
    }
}

@Composable
fun Splash(onDone: () -> Unit) {
    val hs = LocalHs.current
    val name = LocalStrings.current.appName
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1900, easing = LinearEasing))
        delay(500)
        // the very first thing the app does is ask Cafe Bazaar; wait for the answer (the gate screen explains any failure)
        var waited = 0
        while (ir.mrpc.hotshare.core.License.gate == ir.mrpc.hotshare.core.Gate.CHECKING && waited < 8000) { delay(100); waited += 100 }
        onDone()
    }
    val scale by animateFloatAsState(1f, spring(0.5f, 120f), label = "splashScale")
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PulseRings(Modifier.size(360.dp), Cyan)
            OrbitRings(Modifier.size(300.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // short logo intro: nodes appear, the path is drawn, the data dot lands (~1 s, no extra effects)
                LogoGlyph(Modifier.size(width = 120.dp, height = 90.dp), Cyan, Cyan, (progress.value * 1.9f).coerceIn(0f, 1f))
                Spacer(Modifier.height(12.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                // Persian letters must stay joined, so the name fades in as one word there
                if (name.any { it in '\u0600'..'\u06FF' }) Text(name, color = hs.text, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.graphicsLayer { alpha = progress.value })
                else Row {
                    name.forEachIndexed { i, ch ->
                        val a = (progress.value * name.length * 1.35f - i).coerceIn(0f, 1f)
                        Text(
                            ch.toString(), color = hs.text, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 30f; scaleX = scale; scaleY = scale }
                        )
                    }
                }
                }
            }
        }
        if (progress.value >= 1f && ir.mrpc.hotshare.core.License.gate == ir.mrpc.hotshare.core.Gate.CHECKING)
            Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
                Text(LocalStrings.current.gateCheckingTitle, color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        val tag = LocalStrings.current.designedBy
        val a2 = ((progress.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize().padding(bottom = 48.dp), contentAlignment = Alignment.BottomCenter) {
            Text(tag, color = hs.sub, fontSize = 13.sp, modifier = Modifier.graphicsLayer { alpha = a2 })
        }
    }
}
