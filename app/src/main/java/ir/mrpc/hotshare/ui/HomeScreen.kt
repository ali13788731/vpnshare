package ir.mrpc.hotshare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.client.ConnFlow
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.host.HostService

/** Two big actions, then the four connection modes spelled out so nobody has to guess. */
@Composable
fun HomeScreen(nav: Nav, actions: Actions) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    val host by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    var askRole by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 16.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandMark(34.dp)
            Text(s.appName, color = hs.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }

        // Live sessions keep running when you leave their screen, so say so and offer the way to end them.
        if (host.running) SessionCard(s.sharingNow(host.clients), { nav.go(Screen.HOST) }, s.stopShort, { actions.stopHost() })
        when (val f = flow) {
            is ConnFlow.Done -> SessionCard(s.connected + (f.host?.let { " — $it" } ?: ""), { nav.go(Screen.CONNECT) }, s.disconnect) { Connector.disconnect() }
            is ConnFlow.Working, is ConnFlow.NeedWifi -> SessionCard(s.connectingTo + "…", { nav.go(Screen.CONNECT) }, s.cancel) { Connector.cancel() }
            else -> {}
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                CircleAction(Icons.AutoMirrored.Rounded.Send, s.shareTitle) { nav.go(Screen.HOST) }
                CircleAction(Icons.Rounded.Download, s.receiveTitle) { nav.go(Screen.RECEIVE) }
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.pickMode, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                val phone = Icons.Rounded.Smartphone
                val pc = Icons.Rounded.Computer
                ModeRow(phone, phone, s.modePP, s.modePPDesc) { askRole = true }
                ModeRow(phone, pc, s.modePC, s.modePCDesc) { nav.go(Screen.HOST) }
                ModeRow(pc, phone, s.modeCP, s.modeCPDesc) { nav.go(Screen.RECEIVE) }
                ModeRow(pc, pc, s.modeCC, s.modeCCDesc) { nav.go(Screen.WINDOWS) }
            }
        }
    }

    if (askRole) AlertDialog(
        onDismissRequest = { askRole = false },
        containerColor = hs.bg2,
        title = { Text(s.modePP, fontSize = 18.sp) },
        text = { Text(s.whichPhone, fontSize = 14.sp) },
        confirmButton = { TextButton(onClick = { askRole = false; nav.go(Screen.HOST) }) { Text(s.shareTitle) } },
        dismissButton = { TextButton(onClick = { askRole = false; nav.go(Screen.RECEIVE) }) { Text(s.receiveTitle) } }
    )
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val hs = LocalHs.current
    Column(Modifier.pressable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(92.dp).clip(CircleShape).background(Cyan), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Text(label, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun ModeRow(from: ImageVector, to: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    val hs = LocalHs.current
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).clip(RoundedCornerShape(12.dp)).background(hs.bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(from, null, tint = Cyan, modifier = Modifier.size(22.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = hs.sub, modifier = Modifier.size(14.dp))
            Icon(to, null, tint = Cyan, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(desc, color = hs.sub, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SessionCard(title: String, onOpen: () -> Unit, endLabel: String, onEnd: () -> Unit) {
    val s = LocalStrings.current
    val hs = LocalHs.current
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Mint))
                Text(title, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(s.fixOpen, onOpen, Modifier.weight(1f).height(44.dp))
                GhostButton(endLabel, onEnd, Modifier.weight(1f).height(44.dp), tint = Rose)
            }
        }
    }
}
