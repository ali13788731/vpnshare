package ir.mrpc.hotshare.core

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.net.Inet4Address
import java.net.NetworkInterface

@Suppress("DEPRECATION")
object Net {
    private val tetherIf = Regex("^(ap\\d+|swlan\\d+|wlan[1-9]\\d*|softap\\d*|rndis\\d+|ncm\\d+|bt-pan|usb\\d+|p2p-wlan\\d.*)$")
    private val ignoreIf = Regex("^(lo|wlan0|rmnet.*|ccmni.*|tun.*|dummy.*|v4-.*|ifb.*|sit.*|ip6.*|p2p0|eth\\d*)$")

    /** Friendly name of this phone (what the user sees in Settings), falling back to the model. */
    fun deviceName(ctx: Context): String {
        val n = runCatching { Settings.Global.getString(ctx.contentResolver, "device_name") }.getOrNull()
        return (n?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "Android").trim()
    }

    private var app: Context? = null
    fun init(ctx: Context) { app = ctx.applicationContext }

    /** Interface names used by real (non-hotspot) networks: mobile data, the phone's own Wi-Fi client, secure connection. */
    private fun busyInterfaces(): Set<String> = runCatching {
        val c = app ?: return emptySet()
        val cm = c.getSystemService(ConnectivityManager::class.java)
        cm.allNetworks.mapNotNull { cm.getLinkProperties(it)?.interfaceName }.toSet()
    }.getOrDefault(emptySet())

    /** IPv4 of this phone's hotspot/tethering interface (e.g. 192.168.43.1); null when off. */
    fun hotspotIp(): String? = runCatching {
        val all = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp }
        fun ipOf(i: NetworkInterface) = i.inetAddresses.toList().filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress }?.hostAddress
        all.filter { tetherIf.matches(it.name) }.firstNotNullOfOrNull { ipOf(it) }
            ?: run {
                // unusual interface names: accept a private address only if no real network (mobile / Wi-Fi client / secure connection) uses that interface
                val busy = busyInterfaces()
                all.filter { !ignoreIf.matches(it.name) && it.name !in busy }
                    .firstNotNullOfOrNull { i ->
                        i.inetAddresses.toList().filterIsInstance<Inet4Address>()
                            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
                    }
            }
    }.getOrNull()

    /** USB tethering (a cable to a computer or another phone) is active on this phone. */
    fun usbTetherActive(): Boolean = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().any { it.isUp && Regex("^(rndis\\d*|ncm\\d*|usb\\d+)$").matches(it.name) && it.inetAddresses.toList().any { a -> a is Inet4Address } }
    }.getOrDefault(false)

    /** True when the phone has a tethering link up (Wi-Fi hotspot or USB cable tethering): a computer on that link is reachable. */
    fun hasTetherLink(): Boolean = hotspotIp() != null

    /** Name of the phone's own hotspot when Android still lets us read it (best effort, older Android only). */
    @Suppress("DiscouragedPrivateApi")
    fun hotspotSsidGuess(ctx: Context): String? = runCatching {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val m = WifiManager::class.java.getDeclaredMethod("getWifiApConfiguration")
        m.isAccessible = true
        val conf = m.invoke(wm) as? android.net.wifi.WifiConfiguration
        conf?.SSID?.trim('"')?.takeIf { it.isNotBlank() }
    }.getOrNull()

    // ---------- hardware capabilities ----------
    fun hasBluetoothHardware(ctx: Context): Boolean =
        ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE) &&
            ctx.getSystemService(BluetoothManager::class.java)?.adapter != null

    /** Can this phone be *seen* by others over Bluetooth LE (peripheral mode)? Some cheap phones cannot. */
    fun bleAdvertiseSupported(ctx: Context): Boolean = runCatching {
        val a = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        if (!ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE)) return false
        // the advertiser object only exists while Bluetooth is on; the capability flag works either way
        a.isMultipleAdvertisementSupported || a.bluetoothLeAdvertiser != null
    }.getOrDefault(false)

    fun hasWifiHardware(ctx: Context): Boolean =
        ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_WIFI)

    /** Second detection method (reflection) for ROMs with unusual interface names. */
    fun hotspotFlag(ctx: Context): Boolean = runCatching {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val m = WifiManager::class.java.getDeclaredMethod("isWifiApEnabled")
        m.isAccessible = true
        m.invoke(wm) as Boolean
    }.getOrDefault(false)

    /**
     * Is a secure connection other than HotShare's own receiving tunnel running on this phone?
     * (If we are receiving a secure connection ourselves, that tunnel must not count as "your secure connection is on".)
     */
    fun isVpnActive(ctx: Context): Boolean {
        val st = ir.mrpc.hotshare.client.ClientTunnelService.state.value
        if (st is ir.mrpc.hotshare.client.ClientState.Connected || st is ir.mrpc.hotshare.client.ClientState.Connecting) return false
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }

    /** Gateway of the current Wi-Fi (the host phone's IP when joined to its hotspot). */
    fun gatewayIp(ctx: Context): String? = runCatching {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val g = wm.dhcpInfo?.gateway ?: 0
        if (g == 0) null else "${g and 255}.${(g shr 8) and 255}.${(g shr 16) and 255}.${(g shr 24) and 255}"
    }.getOrNull()

    /** Gateway of a specific network (used for networks joined through WifiNetworkSpecifier). */
    fun gatewayOf(ctx: Context, n: Network): String? = runCatching {
        val lp = ctx.getSystemService(ConnectivityManager::class.java).getLinkProperties(n) ?: return null
        lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
            ?: lp.linkAddresses.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
                ?.let { it.substringBeforeLast('.') + ".1" }
    }.getOrNull()

    /** This phone's own IPv4 address on a network (the base for finding a computer on the same Wi-Fi). */
    fun ipv4Of(ctx: Context, n: Network): String? = runCatching {
        ctx.getSystemService(ConnectivityManager::class.java).getLinkProperties(n)
            ?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
    }.getOrNull()

    /** IPv4 on the Wi-Fi this phone is connected to (not the hotspot): a computer on the same Wi-Fi can reach us there. */
    fun wifiIp(ctx: Context): String? = wifiNetwork(ctx)?.let { ipv4Of(ctx, it) }

    fun hasIpv4(ctx: Context, n: Network): Boolean = runCatching {
        ctx.getSystemService(ConnectivityManager::class.java).getLinkProperties(n)
            ?.linkAddresses?.any { it.address is Inet4Address } == true
    }.getOrDefault(false)

    fun wifiNetwork(ctx: Context): Network? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.firstOrNull {
            val c = cm.getNetworkCapabilities(it)
            c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }

    /** Name of the Wi-Fi this phone is on right now, or null when unknown (Android hides it without the location/nearby permission). */
    fun currentSsid(ctx: Context): String? = runCatching {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val s = wm.connectionInfo?.ssid?.trim('"')
        if (s.isNullOrBlank() || s == "<unknown ssid>" || s == "0x") null else s
    }.getOrNull()

    /** Before Android 13 the Wi-Fi scan list stays empty while the phone's location switch is off. */
    fun locationOn(ctx: Context): Boolean = runCatching {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled else true
    }.getOrDefault(true)

    fun isWifiConnected(ctx: Context) = wifiNetwork(ctx) != null

    fun bluetoothOn(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    }.getOrDefault(false)

    private fun open(ctx: Context, vararg intents: Intent) {
        for (i in intents) {
            try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
    }

    fun openHotspotSettings(ctx: Context) = open(
        ctx,
        Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )

    fun openWifiSettings(ctx: Context) = open(ctx, Intent(Settings.ACTION_WIFI_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun openLocationSettings(ctx: Context) = open(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun openBatterySettings(ctx: Context) = open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun openBluetoothSettings(ctx: Context) = open(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun openVpnSettings(ctx: Context) = open(
        ctx,
        Intent(Settings.ACTION_VPN_SETTINGS),
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )

    fun wifiEnabled(ctx: Context): Boolean = runCatching {
        (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
    }.getOrDefault(false)

    /**
     * Android 10+ doesn't let apps toggle Wi-Fi, but it does allow the small in-app Wi-Fi panel
     * (one tap to switch on). Older versions can be switched on directly.
     */
    fun openWifiPanel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 29) {
            val ok = runCatching {
                (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).setWifiEnabled(true)
            }.getOrDefault(false)
            if (!ok) openWifiSettings(ctx)
            return
        }
        open(ctx, Intent(Settings.Panel.ACTION_WIFI), Intent(Settings.ACTION_WIFI_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    }

    fun ignoringBattery(ctx: Context): Boolean = runCatching {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrDefault(false)
}
