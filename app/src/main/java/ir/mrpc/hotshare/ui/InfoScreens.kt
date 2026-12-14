package ir.mrpc.hotshare.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.Security
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Diagnostics

/** Menu -> Troubleshooting: live self-check with a plain-language fix for each problem + a report for support. */
@Composable
fun DiagnosticsScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val checks = remember(tick) { Diagnostics.checks(ctx) }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.dgTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            checks.forEach { c ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(if (c.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = if (c.ok) Mint else Amber)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(c.title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (!c.ok) Text(c.fix, color = hs.sub, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
            GhostButton(s.dgRecheck, { tick++ }, Modifier.fillMaxWidth())
            GradientButton(s.dgShare, {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "HotShare report")
                    putExtra(Intent.EXTRA_TEXT, Diagnostics.report(ctx))
                }
                runCatching { ctx.startActivity(Intent.createChooser(send, "HotShare").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Share)
            Text(s.dgPrivacy, color = hs.sub, fontSize = 12.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
fun PrivacyScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    Column(Modifier.fillMaxSize()) {
        TopBar(s.privacyTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassCard(Modifier.fillMaxWidth().appear(0)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconBubble(Icons.Rounded.Security, Mint, 38.dp)
                        Text(s.privacyIntro, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    }
                    Text(s.privacy, color = hs.sub, fontSize = 14.sp, lineHeight = 23.sp)
                }
            }
        }
    }
}

@Composable
fun AboutScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.aboutTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
        ) {
            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                PulseRings(Modifier.fillMaxSize(), Violet)
                OrbitRings(Modifier.size(170.dp))
                BrandMark(80.dp)
            }
            Text(s.appName, color = hs.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Text(s.tagline, color = hs.sub, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text("${s.version} $ver", color = hs.sub, fontSize = 13.sp)
            Text(s.designedBy, color = hs.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
