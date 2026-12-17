package ir.mrpc.hotshare.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Gate
import ir.mrpc.hotshare.core.License
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Home card: how much of the free 300 MB is left (exact, counted in bytes), or "subscribed".
 * Also shows the live state of the Cafe Bazaar check, so people can see the number is not made up.
 */
@Composable
fun QuotaCard(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val subscribed = License.subscribed
    val gate = License.gate
    val limit = License.TRIAL_BYTES
    val used = License.used.coerceIn(0L, limit)
    val leftBytes = limit - used
    val frac = used.toFloat() / limit

    // the ring fills with a spring when the screen opens and glides when usage grows
    val shown by animateFloatAsState(if (subscribed) 1f else frac, tween(1100, easing = FastOutSlowInEasing), label = "quotaFrac")
    val tone by animateColorAsState(
        when { subscribed -> Mint; frac >= 0.9f -> Rose; frac >= 0.7f -> Amber; else -> Cyan }, tween(600), label = "quotaTone"
    )
    // the number counts down to the real value
    val leftMb by animateFloatAsState(leftBytes / 1048576f, tween(1200, easing = FastOutSlowInEasing), label = "leftMb")

    val inf = rememberInfiniteTransition(label = "quotaInf")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "spin")
    val glow by inf.animateFloat(0.35f, 0.85f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")

    GlassCard(Modifier.fillMaxWidth(), radius = 22.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // ── ring ──
                Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 13.dp.toPx()
                        val pad = w / 2 + 3.dp.toPx()
                        val sz = Size(size.width - pad * 2, size.height - pad * 2)
                        val tl = Offset(pad, pad)
                        // soft halo
                        drawCircle(tone.copy(alpha = 0.10f * glow), size.minDimension / 2f)
                        // track
                        drawArc(hs.cardStroke, 0f, 360f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
                        // 10 tick marks, one per 30 MB
                        for (i in 0 until 10) rotate(-90f + i * 36f, center) {
                            drawLine(hs.sub.copy(alpha = 0.35f), Offset(size.width - 2.dp.toPx(), size.height / 2), Offset(size.width - 6.dp.toPx(), size.height / 2), 1.5f)
                        }
                        // value: grows clockwise from the top (the remaining part is drawn, so the ring empties as you use data)
                        val remain = if (subscribed) 1f else (1f - shown).coerceIn(0f, 1f)
                        if (remain > 0.002f) {
                            rotate(-90f, center) {
                                drawArc(
                                    Brush.sweepGradient(listOf(tone.copy(alpha = 0.55f), tone, tone.copy(alpha = 0.55f)), center),
                                    0f, 360f * remain, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round)
                                )
                            }
                            // a bright dot rides on the end of the arc
                            val ang = Math.toRadians((-90.0 + 360.0 * remain))
                            val r = sz.width / 2f
                            val e = Offset(center.x + (r * Math.cos(ang)).toFloat(), center.y + (r * Math.sin(ang)).toFloat())
                            drawCircle(Color.White, w * 0.30f, e)
                            drawCircle(tone.copy(alpha = 0.35f * glow), w * 0.95f, e)
                        }
                        // spinning highlight (only a hint of life)
                        rotate(spin, center) {
                            drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (hs.dark) 0.10f else 0.35f), Color.Transparent), center),
                                0f, 90f, false, tl, sz, style = Stroke(w * 0.6f, cap = StrokeCap.Round))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (subscribed) {
                            Icon(Icons.Rounded.AllInclusive, null, tint = Mint, modifier = Modifier.size(38.dp))
                        } else {
                            Text(mb(s.fa, leftMb), color = hs.text, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            Text(if (s.fa) "مگابایت مانده" else "MB left", color = hs.sub, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                // ── text ──
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (subscribed) (if (s.fa) "اشتراک فعال، بدون محدودیت" else "Subscribed, no limit")
                        else (if (s.fa) "تست رایگان ۳۰۰ مگابایتی" else "300 MB free trial"),
                        color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 24.sp
                    )
                    if (!subscribed) {
                        Text(
                            if (s.fa) "${mb(true, used / 1048576f)} از ۳۰۰ مگابایت مصرف شده"
                            else "${mb(false, used / 1048576f)} of 300 MB used",
                            color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp
                        )
                        // thin bar with the same fraction, in case the ring is hard to read at a glance
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(hs.cardStroke)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceIn(0.01f, 1f)).clip(RoundedCornerShape(3.dp)).background(tone))
                        }
                        Text(
                            when {
                                leftBytes <= 0L -> if (s.fa) "تست تمام شد؛ برای ادامه اشتراک بخرید" else "Trial over; subscribe to continue"
                                frac >= 0.9f -> if (s.fa) "کم مانده! قبل از قطع شدن اشتراک بگیرید" else "Almost gone. Subscribe before it stops"
                                else -> if (s.fa) "شیر و دریافت هر دو از این حجم کم می‌شود" else "Both sharing and receiving use this"
                            },
                            color = if (frac >= 0.9f) hs.errText else hs.sub, fontSize = 11.5.sp, lineHeight = 17.sp
                        )
                    } else {
                        Text(if (s.fa) "هر چقدر می‌خواهی شیر کن یا دریافت کن." else "Share and receive as much as you like.", color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }

            BazaarStatus()

            if (!subscribed) GradientButton(
                if (s.fa) "خرید اشتراک (بدون محدودیت)" else "Subscribe (no limit)", { nav.go(Screen.SUBSCRIBE) },
                Modifier.fillMaxWidth(), Icons.Rounded.ShoppingCart
            )
        }
    }
}

/** One line: is the number confirmed by Cafe Bazaar right now? Updates by itself, with a pulsing dot while it asks. */
@Composable
private fun BazaarStatus() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val gate = License.gate
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis(); License.tick() } }
    val ago = if (License.lastOkAt == 0L) -1L else ((now - License.lastOkAt) / 1000).coerceAtLeast(0)
    val ok = gate == Gate.OK
    val c by animateColorAsState(if (ok) Mint else if (gate == Gate.CHECKING) Cyan else Amber, tween(400), label = "bzColor")
    val t = rememberInfiniteTransition(label = "bz")
    val p by t.animateFloat(0.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "bzPulse")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(10.dp).graphicsLayer { alpha = if (gate == Gate.CHECKING) p else 1f }.clip(CircleShape).background(c))
        Icon(Icons.Rounded.Storefront, null, tint = c, modifier = Modifier.size(18.dp))
        Text(
            when {
                ok && ago >= 0 -> if (s.fa) "تأیید کافه‌بازار · ${s.digits(ago.toString())} ثانیه پیش" else "Confirmed by Cafe Bazaar · ${ago}s ago"
                gate == Gate.CHECKING -> if (s.fa) "در حال پرسیدن از کافه‌بازار…" else "Asking Cafe Bazaar…"
                gate == Gate.TRIAL_OVER -> if (s.fa) "تست تمام شد (تأیید کافه‌بازار)" else "Trial over (Cafe Bazaar confirmed)"
                else -> if (s.fa) "کافه‌بازار جواب نداده؛ دوباره امتحان می‌شود" else "Cafe Bazaar did not answer; retrying"
            },
            color = hs.text, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1
        )
        Icon(Icons.Rounded.Refresh, null, tint = c, modifier = Modifier.size(20.dp).pressable { License.checkAsync() })
    }
}

/** 273.4 → "273.4" or "۲۷۳٫۴" */
private fun mb(fa: Boolean, v: Float): String {
    val x = String.format(Locale.US, "%.1f", v.coerceAtLeast(0f))
    return if (fa) ir.mrpc.hotshare.core.Strings(true).digits(x).replace('.', '٫') else x
}
