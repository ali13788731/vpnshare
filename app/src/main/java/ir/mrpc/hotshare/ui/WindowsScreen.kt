package ir.mrpc.hotshare.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.core.WinInstaller
import ir.mrpc.hotshare.core.WinInstaller.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Menu -> Windows version: two ways to put the program on a computer, explained, plus the phone app for other phones. */
@Composable
fun WindowsScreen(nav: Nav) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(Kind.SETUP) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { WinInstaller.saveTo(ctx, pending, uri) }
            Toast.makeText(ctx, if (ok) s.winSaved else s.winSaveFailed, Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(s.winTitle, onBack = nav.back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(s.winWhat, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
            PackageCard(Kind.SETUP, Icons.Rounded.Computer, Cyan, s.winInstTitle, s.winInstDesc) { pending = it; save.launch(it.zip) }
            PackageCard(Kind.PORTABLE, Icons.Rounded.Usb, Violet, s.winPortTitle, s.winPortDesc) { pending = it; save.launch(it.zip) }
            Text(s.winUnsure, color = hs.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.winStepsTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(s.winSteps, color = hs.sub, fontSize = 13.sp, lineHeight = 22.sp)
                }
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBubble(Icons.Rounded.Android, Mint, 42.dp)
                        Column(Modifier.weight(1f)) {
                            Text(s.apkTitle, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(s.apkDesc, color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                    GhostButton(s.apkSend, { runCatching { WinInstaller.shareApk(ctx) } }, Modifier.fillMaxWidth(), Icons.Rounded.Share)
                }
            }
        }
    }
}

@Composable
private fun PackageCard(kind: Kind, icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, title: String, desc: String, onSave: (Kind) -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val ctx = LocalContext.current
    val has = remember { WinInstaller.available(ctx, kind) }
    var size by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { if (has) withContext(Dispatchers.IO) { size = WinInstaller.sizeBytes(ctx, kind) } }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBubble(icon, color, 42.dp)
                Column(Modifier.weight(1f)) {
                    Text(title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (has && size > 0) Text(formatBytes(size), color = hs.sub, fontSize = 12.sp)
                }
            }
            Text(desc, color = hs.sub, fontSize = 13.sp, lineHeight = 21.sp)
            if (has) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton(s.winSaveZip, { onSave(kind) }, Modifier.weight(1f), Icons.Rounded.Save)
                GhostButton(s.winShareZip, { runCatching { WinInstaller.share(ctx, kind) } }, Modifier.weight(1f).height(52.dp), Icons.Rounded.Share)
            } else Text(s.winMissing, color = hs.sub, fontSize = 12.sp)
        }
    }
}
