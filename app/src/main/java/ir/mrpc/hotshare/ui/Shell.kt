package ir.mrpc.hotshare.ui

import android.bluetooth.BluetoothDevice
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mrpc.hotshare.ble.NearbyDevice
import ir.mrpc.hotshare.core.Offer

/** Every page is its own screen. Tabs (bottom bar) are only Home, Menu and Help; everything else opens from them. */
enum class Screen(val tab: Boolean = false) {
    SPLASH, HOME(true), GUIDE(true), MENU(true),
    HOST, RECEIVE, SCAN, CONNECT,
    SETUP, SET_SHARE, SET_LOOK, SET_GENERAL, PRIVACY, ABOUT, WINDOWS, DIAG, SUBSCRIBE, MONITOR
}

class Nav(
    val go: (Screen) -> Unit,
    val back: () -> Unit,
    val tab: (Screen) -> Unit
)

class Actions(
    val startHost: () -> Unit,
    val stopHost: () -> Unit,
    val connectDevice: (NearbyDevice, BluetoothDevice?) -> Unit,
    val connectOffer: (Offer) -> Unit,
    val connectCode: (String) -> Unit,
    val requestPerms: (Array<String>, (Boolean) -> Unit) -> Unit,
    val enableBluetooth: () -> Unit,
    val enableLocation: ((Boolean) -> Unit) -> Unit,
    /** Opens Cafe Bazaar's payment page for a subscription SKU; the callback gets an error text when it fails. */
    val buy: (String, (String) -> Unit) -> Unit
)

/**
 * Fixed bottom bar. It sits *below* the screen content (not on top of it), so nothing can ever
 * slide under it, and it respects the phone's system navigation bar.
 */
@Composable
fun BottomNavBar(selected: Screen, onSelect: (Screen) -> Unit, modifier: Modifier = Modifier, progress: Float? = null) {
    val hs = LocalHs.current
    val s = LocalStrings.current
    val items: List<Triple<Screen, ImageVector, String>> = listOf(
        Triple(Screen.HOME, Icons.Rounded.Home, s.navHome),
        Triple(Screen.GUIDE, Icons.Rounded.MenuBook, s.navHelp),
        Triple(Screen.MENU, Icons.Rounded.GridView, s.navMenu)
    )
    Column(modifier.fillMaxWidth().background(hs.card)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(hs.cardStroke))
        // a short bar slides under the icons while a page is being swiped
        if (progress != null) BoxWithConstraints(Modifier.fillMaxWidth().height(3.dp)) {
            val w = maxWidth / items.size
            Box(Modifier.offset(x = w * progress).width(w).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.width(36.dp).fillMaxHeight().clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)).background(Cyan))
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            items.forEach { (scr, icon, label) ->
                val tint = if (scr == selected) Cyan else hs.sub
                Column(Modifier.weight(1f).height(50.dp).pressable { onSelect(scr) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
                    Text(label, color = tint, fontSize = 11.sp, fontWeight = if (scr == selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, tint: Color? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val fg = tint ?: LocalHs.current.text
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp).pressable(onClick = onBack).clip(RoundedCornerShape(22.dp))
                    .background(if (tint != null) Color.Black.copy(alpha = 0.45f) else Color.Transparent),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = fg) }
        }
        Text(title, color = fg, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
        trailing()
    }
}
