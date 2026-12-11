package ir.mrpc.hotshare.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.WinInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Menu -> Windows version: get the real installer out of this app and onto a computer. */
@Composable
fun WindowsScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(0L) }
    var sha by remember { mutableStateOf("") }
    val has = remember { WinInstaller.available(ctx) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { size = WinInstaller.sizeBytes(ctx); sha = WinInstaller.sha256(ctx) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { WinInstaller.saveTo(ctx, uri) }
            Toast.makeText(ctx, if (ok) s.winSaved else s.winSaveFailed, Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.winTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.winWhat, color = hs.text, fontSize = 14.sp, lineHeight = 22.sp)
                    if (has) Text("${s.appName} · ${formatBytes(size)}", color = hs.sub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    if (sha.isNotEmpty()) Text("${if (s.fa) "اثر انگشت فایل" else "SHA-256"}: ${sha.take(16)}…${sha.takeLast(8)}", color = hs.sub, fontSize = 11.sp)
                }
            }
            if (has) {
                GradientButton(s.winSave, { save.launch("HotShare-Setup.exe") }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Save)
                GhostButton(s.winShare, { runCatching { WinInstaller.share(ctx) } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Share)
            } else {
                Text(s.winMissing, color = hs.sub, fontSize = 13.sp)
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.winStepsTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(s.winSteps, color = hs.sub, fontSize = 13.sp, lineHeight = 22.sp)
                }
            }
        }
    }
}
