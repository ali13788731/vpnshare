package ir.mrpc.hotshare.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.graphicsLayer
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
    val sharing = host.running
    val receiving = flow is ConnFlow.Done || flow is ConnFlow.Working || flow is ConnFlow.NeedWifi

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

        QuotaCard(nav)

        AboutCard()

        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroBrush).padding(vertical = 26.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CircleAction(Icons.AutoMirrored.Rounded.Send, s.shareTitle, enabled = !receiving) { nav.go(Screen.HOST) }
                CircleAction(Icons.Rounded.Download, s.receiveTitle, enabled = !sharing) { nav.go(Screen.RECEIVE) }
            }
        }
        if (sharing) Text(s.lockedByShare, color = hs.sub, fontSize = 12.sp)
        if (receiving) Text(s.lockedByReceive, color = hs.sub, fontSize = 12.sp)

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.pickMode, color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                val phone = Icons.Rounded.Smartphone
                val pc = Icons.Rounded.Computer
                ModeRow(phone, phone, s.modePP, s.modePPDesc, Cyan, true) { askRole = true }
                ModeRow(phone, pc, s.modePC, s.modePCDesc, Mint, !receiving) { nav.go(Screen.HOST) }
                ModeRow(pc, phone, s.modeCP, s.modeCPDesc, Amber, !sharing) { nav.go(Screen.RECEIVE) }
                ModeRow(pc, pc, s.modeCC, s.modeCCDesc, Violet, true) { nav.go(Screen.WINDOWS) }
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
private fun CircleAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.pressable(enabled, onClick).graphicsLayer { alpha = if (enabled) 1f else 0.4f }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(40.dp))
        }
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun ModeRow(from: ImageVector, to: ImageVector, title: String, desc: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    val hs = LocalHs.current
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.4f }.pressable(enabled, onClick).clip(RoundedCornerShape(12.dp)).background(hs.bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(color).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(from, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(13.dp))
            Icon(to, null, tint = Color.White, modifier = Modifier.size(20.dp))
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

/** "What is this app?" - one line when closed, opens with a tap. */
@Composable
private fun AboutCard() {
    val s = LocalStrings.current
    val hs = LocalHs.current
    var open by rememberSaveable { mutableStateOf(false) }
    val rot by animateFloatAsState(if (open) 180f else 0f, tween(300), label = "aboutArrow")
    GlassCard(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Column(Modifier.animateContentSize(tween(300)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Info, null, tint = Cyan, modifier = Modifier.size(20.dp))
                Text(if (s.fa) "این برنامه چیست؟" else "What is this app?", color = hs.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = hs.sub, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = rot })
            }
            if (open) Text(
                if (s.fa) "این برنامه خودش اتصال امن (VPN) نیست و سرور ندارد. فقط اینترنت یا اتصال امنی را که روی یک گوشی داری با گوشی یا کامپیوتر دیگر شیر می‌کند.\n\n۱. روی گوشی اول VPN خودت را روشن کن و «اشتراک» را بزن.\n۲. یکی از روش‌ها را انتخاب کن: وای‌فای مشترک، هات‌اسپات، بلوتوث یا کابل. همه را لازم نیست روشن کنی.\n۳. روی گوشی دوم «دریافت» را بزن و همان روش را انتخاب کن.\n\nسرعت و دسترسی به VPN گوشی اول بستگی دارد؛ مصرف دیتا هم از همان گوشی است."
                else "This app is not a VPN and has no servers. It only shares the internet or VPN you already have on one phone with another phone or computer.\n\n1. On the first phone turn on your VPN and tap Share.\n2. Pick ONE method: same Wi-Fi, hotspot, Bluetooth or cable.\n3. On the second phone tap Receive and pick the same method.\n\nSpeed and access depend on the first phone's VPN, and its data is used.",
                color = hs.sub, fontSize = 13.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
}
