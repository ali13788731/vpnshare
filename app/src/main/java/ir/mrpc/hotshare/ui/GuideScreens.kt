package ir.mrpc.hotshare.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Diagnostics
import ir.mrpc.hotshare.core.HelpContent
import ir.mrpc.hotshare.core.Prefs

/** Help -> Full guide: every feature, step by step, with search. */
@Composable
fun GuideScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val fa = Prefs.lang == "fa"
    var q by remember { mutableStateOf("") }
    val open = remember { mutableStateMapOf<Int, Boolean>() }
    val all = remember(fa) { HelpContent.sections(fa) }
    val shown = all.withIndex().filter { (_, g) -> q.isBlank() || (g.title + g.lines.joinToString(" ")).contains(q.trim(), ignoreCase = true) }
    val faq = remember(fa) { HelpContent.faq(fa) }.filter { (a, b) -> q.isBlank() || (a + b).contains(q.trim(), ignoreCase = true) }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.guideTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(s.guideSearch) })
            if (shown.isEmpty() && faq.isEmpty()) Text(s.guideNoResult, color = hs.sub, fontSize = 13.sp)
            shown.forEach { (i, g) ->
                val isOpen = q.isNotBlank() || open[i] == true
                GlassCard(Modifier.fillMaxWidth(), onClick = { open[i] = !(open[i] ?: false) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${s.n(i + 1)}. ${g.title}", color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (isOpen) g.lines.forEachIndexed { k, line ->
                            Text((if (g.numbered) "${s.n(k + 1)}) " else "• ") + line, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                        }
                    }
                }
            }
            if (faq.isNotEmpty()) {
                Text(s.helpFaqTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                faq.forEach { (a, b) ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(a, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(b, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                        }
                    }
                }
            }
        }
    }
}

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
