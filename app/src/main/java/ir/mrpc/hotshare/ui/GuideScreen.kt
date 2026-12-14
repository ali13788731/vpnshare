package ir.mrpc.hotshare.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.Guide
import ir.mrpc.hotshare.core.Prefs

/** The guide tab: pick the mode, follow the numbered steps with their pictures; problems at the bottom. */
@Composable
fun GuideScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val fa = Prefs.lang == "fa"
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var mode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(-1) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(s.navHelp, color = hs.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(s.modePP, s.modePC, s.modeCP, s.modeCC).forEachIndexed { i, label ->
                Text(
                    label, color = if (i == mode) Color.White else hs.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.pressable { mode = i }.clip(RoundedCornerShape(50)).background(if (i == mode) Cyan else hs.card).padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // modes with a computer: the program has to get there first; phone to phone: the second phone needs the app
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (mode == 0) s.apkTitle else s.guideWinT, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(if (mode == 0) s.guideApkD else s.guideWinD, color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    GhostButton(if (mode == 0) s.apkSend else s.guideWinBtn, { if (mode == 0) runCatching { ir.mrpc.hotshare.core.WinInstaller.shareApk(ctx) } else nav.go(Screen.WINDOWS) }, Modifier.height(44.dp))
                }
            }
            Guide.steps(fa)[mode].forEachIndexed { i, step ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Cyan), contentAlignment = Alignment.Center) {
                                Text(s.n(i + 1), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(step.title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        }
                        Text(step.text, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                        Picture(step.picture + if (fa) "-fa" else "-en")
                    }
                }
            }
            Text(s.problems, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Guide.problems(fa).forEachIndexed { i, (q, a) ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { open = if (open == i) -1 else i }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(q, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (open == i) Text(a, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Picture(name: String) {
    val ctx = LocalContext.current
    val image = remember(name) {
        runCatching { ctx.assets.open("guide/$name.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
    } ?: return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            image, null, contentScale = ContentScale.FillWidth,
            modifier = (if (name.startsWith("ph")) Modifier.width(200.dp) else Modifier.fillMaxWidth())
                .aspectRatio(image.width.toFloat() / image.height).clip(RoundedCornerShape(12.dp))
        )
    }
}
