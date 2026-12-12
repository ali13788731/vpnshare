package ir.mrpc.hotshare.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Gate
import ir.mrpc.hotshare.core.License
import ir.mrpc.hotshare.host.Cat
import ir.mrpc.hotshare.host.HostService

private fun catColor(c: Cat, sub: Color) = when (c) {
    Cat.WEB -> Cyan
    Cat.IMAGE -> Pink
    Cat.VIDEO -> Violet
    Cat.DOWNLOAD -> Amber
    Cat.SOCIAL -> Rose
    Cat.CHAT -> Mint
    Cat.OTHER -> sub
}

private fun openBazaar(ctx: android.content.Context) {
    val pm = ctx.packageManager
    val i = pm.getLaunchIntentForPackage("com.farsitel.bazaar")
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/app/com.farsitel.bazaar")).addCategory(Intent.CATEGORY_BROWSABLE)
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Trial usage bar (used of 300 MB). */
@Composable
private fun TrialBar() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val used = License.used
    val limit = License.TRIAL_BYTES
    val frac = (used.toFloat() / limit).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.subTrialUsed(used, limit), color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(hs.cardStroke)) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(if (frac >= 0.9f) Rose else Cyan))
        }
        Text(s.subTrialLeft(License.remainingBytes), color = hs.sub, fontSize = 12.sp)
    }
}

/** The two plans. Prices live in Cafe Bazaar; the button opens Bazaar's own payment page. */
@Composable
fun PlansPanel(actions: Actions, onMsg: (String) -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    @Composable
    fun Plan(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, title: String, desc: String, sku: String) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBubble(icon, color, 46.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(desc, color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
                GradientButton(s.subBuy, { actions.buy(sku, onMsg) }, Modifier.fillMaxWidth(), Icons.Rounded.ShoppingCart)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Plan(Icons.Rounded.CalendarMonth, Cyan, s.subMonthly, s.subMonthlyDesc, License.SKU_MONTHLY)
        Plan(Icons.Rounded.Star, Amber, s.subYearly, s.subYearlyDesc, License.SKU_YEARLY)
        Text(s.subPriceNote, color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Full-screen lock. Shown on top of everything whenever [License.gate] is not OK:
 * first start without internet / Bazaar, Bazaar silent for too long, or the trial is over.
 */
@Composable
fun GateScreen(gate: Gate, actions: Actions) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(hs.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            BrandMark(72.dp)
            when (gate) {
                Gate.CHECKING -> {
                    CircularProgressIndicator(color = Cyan)
                    Text(s.gateCheckingTitle, color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center)
                    Text(s.gateCheckingBody, color = hs.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                }
                Gate.TRIAL_OVER -> {
                    Icon(Icons.Rounded.Lock, null, tint = Rose, modifier = Modifier.size(44.dp))
                    Text(s.gateTrialTitle, color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, textAlign = TextAlign.Center)
                    Text(s.trialOver, color = hs.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                    Text(s.gateStopNote, color = hs.errText, fontSize = 13.sp, textAlign = TextAlign.Center)
                    if (msg.isNotEmpty()) Text(msg, color = hs.errText, fontSize = 13.sp, textAlign = TextAlign.Center)
                    PlansPanel(actions) { msg = it }
                    GhostButton(s.subRefresh, { License.checkAsync() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh)
                }
                else -> {
                    val (icon, title, body) = when (gate) {
                        Gate.NO_INTERNET -> Triple(Icons.Rounded.WifiOff, s.gateNoNetTitle, s.gateNoNetBody)
                        Gate.NO_BAZAAR -> Triple(Icons.Rounded.Storefront, s.gateNoBazaarTitle, s.gateNoBazaarBody)
                        else -> Triple(Icons.Rounded.CloudOff, s.gateErrTitle, s.gateErrBody)
                    }
                    Icon(icon, null, tint = Amber, modifier = Modifier.size(48.dp))
                    Text(title, color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, textAlign = TextAlign.Center)
                    Text(body, color = hs.sub, fontSize = 14.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
                    GradientButton(s.gateRetry, { License.checkAsync() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh)
                    if (gate == Gate.NO_INTERNET)
                        GhostButton(s.openHotspot, { runCatching { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, Modifier.fillMaxWidth(), Icons.Rounded.Wifi)
                    else
                        GhostButton(s.gateOpenBazaar, { openBazaar(ctx) }, Modifier.fillMaxWidth(), Icons.Rounded.Storefront)
                }
            }
        }
    }
}

/** Menu -> "My subscription": status, trial bar and the two plans. */
@Composable
fun SubscribeScreen(nav: Nav, actions: Actions) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.subMy, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (License.subscribed) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(28.dp))
                            Text(s.subActive, color = hs.okText, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        }
                        Text(s.subActiveDesc, color = hs.sub, fontSize = 13.sp, lineHeight = 20.sp)
                    } else {
                        Text(s.subTrialTitle, color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        TrialBar()
                    }
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = hs.errText, fontSize = 13.sp)
            if (!License.subscribed) PlansPanel(actions) { msg = it }
            GhostButton(s.subRefresh, { License.checkAsync() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh)
            Text(s.subWindowsFree, color = hs.sub, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** What went through the host in this session (estimate; no content is read). */
@Composable
fun MonitorScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val snap by HostService.traffic.collectAsState()
    val info by HostService.state.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar(s.monTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(s.monIntro, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
            val sn = snap
            if (sn == null || sn.total == 0L) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(s.monEmpty, color = hs.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                }
            } else {
                val total = sn.total
                val bulk = ((sn.bytes[Cat.VIDEO] ?: 0L) + (sn.bytes[Cat.DOWNLOAD] ?: 0L)) * 100 / total
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.monTotal, color = hs.sub, fontSize = 13.sp)
                            Text(formatBytes(total), color = hs.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.monPeak, color = hs.sub, fontSize = 13.sp)
                            Text(formatSpeed(sn.peakDownBps), color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(s.monVerdictText(sn.peakDownBps, bulk.toInt(), true), color = hs.text, fontSize = 13.sp, lineHeight = 21.sp)
                    }
                }
                SectionHeader(s.monByKind)
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Cat.values().sortedByDescending { sn.bytes[it] ?: 0L }.filter { (sn.bytes[it] ?: 0L) > 0 }.forEach { c ->
                            val b = sn.bytes[c] ?: 0L
                            val col = catColor(c, hs.sub)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(s.catName(c), color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("${formatBytes(b)}  ·  ${s.n((b * 100 / total).toInt())}٪".let { if (s.fa) it else it.replace('٪', '%') }, color = hs.sub, fontSize = 12.sp)
                                }
                                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(hs.cardStroke)) {
                                    Box(Modifier.fillMaxWidth((b.toFloat() / total).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(col))
                                }
                            }
                        }
                    }
                }
                if (sn.perDevice.size > 1) {
                    SectionHeader(s.monByDevice)
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            sn.perDevice.entries.sortedByDescending { it.value.values.sum() }.forEach { (id, m) ->
                                val name = info.devices.firstOrNull { it.id == id }?.name ?: id
                                val sum = m.values.sum()
                                val top = m.entries.maxByOrNull { it.value }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(name, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(formatBytes(sum), color = hs.sub, fontSize = 12.sp)
                                    }
                                    if (top != null && top.value > 0) Text(s.catName(top.key), color = catColor(top.key, hs.sub), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                if (sn.topHosts.isNotEmpty()) {
                    SectionHeader(s.monTopSites)
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sn.topHosts.forEach { (h, b) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(h, color = hs.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    Text(formatBytes(b), color = hs.sub, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Small card on the devices tab that opens the monitor. */
@Composable
fun MonitorEntry(onClick: () -> Unit) {
    val s = LocalStrings.current
    MenuCard(Icons.Rounded.Insights, Violet, s.monTitle, s.monMenuDesc, 0, onClick)
}
