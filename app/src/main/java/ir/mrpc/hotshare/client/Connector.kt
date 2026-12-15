package ir.mrpc.hotshare.client

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import ir.mrpc.hotshare.ble.BleClient
import ir.mrpc.hotshare.ble.BleResult
import ir.mrpc.hotshare.ble.BtLinkClient
import ir.mrpc.hotshare.ble.BtLinkProto
import ir.mrpc.hotshare.ble.BtResult
import ir.mrpc.hotshare.ble.NearbyDevice
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Offer
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.core.Prefs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class ConnError {
    WRONG_CODE, UNREACHABLE, ENGINE, VPN_DENIED, BAD_QR, DENIED, BLE, CANCELED,
    /** The host's Wi-Fi password is wrong / was changed, or the hotspot is out of range. */
    WIFI_PASSWORD,
    /** The phone left the host's Wi-Fi while connected (hotspot off, out of range, password changed). */
    WIFI_LOST,
    /** Wi-Fi is fine but the host stopped sharing. */
    HOST_STOPPED,
    /** Kept for old callers: connection dropped for an unknown reason. */
    LOST,
    WIFI,
    /** The Bluetooth link to the host broke while connected. */
    BT_LOST
}

/** Plain-language reason shown under the error (the technical details also go to the diagnostic log). */
enum class Why { VPN_PERMISSION, ENGINE_LOAD, ENGINE_START, ENGINE_STOPPED, NO_ANSWER, LICENSE, BT_LOST, UNEXPECTED }

/** The four ways two devices can be linked. Which one is used is decided automatically, best first. */
enum class LinkKind { WIFI, BLUETOOTH, HOTSPOT, USB }

enum class Stage { REQUEST, WIFI, BT, VERIFY, TUNNEL }

/** Why the "join the host's Wi-Fi" guide is shown. */
enum class WifiReason {
    NOT_CONNECTED,   // phone is on no Wi-Fi
    WRONG_NETWORK,   // phone is on another Wi-Fi than the host's hotspot
    JOIN_FAILED,     // automatic joining failed (wrong / changed password, out of range)
    NOT_HOST         // joined a network, but the host isn't sharing on it
}

sealed class ConnFlow {
    data object Idle : ConnFlow()
    data class Working(val stage: Stage, val host: String?) : ConnFlow()
    /**
     * The phone is not on the host's Wi-Fi yet. The app does NOT scan or list networks: it names the
     * hotspot ([expected], when known), opens the phone's own Wi-Fi settings on request and keeps checking
     * by itself until the host is reachable.
     */
    data class NeedWifi(
        val expected: String?,
        val psk: String?,
        val reason: WifiReason,
        val current: String?,
        val host: String?
    ) : ConnFlow() {
        val hasKey get() = !psk.isNullOrEmpty()
    }
    data class Failed(val error: ConnError) : ConnFlow()
    data class Done(val host: String?) : ConnFlow()
}

/**
 * Orchestrates the receiver side: ask host (BLE) -> join Wi-Fi -> verify -> start secure connection tunnel.
 * The secure connection permission must already have been granted by the caller (needs an Activity).
 */
object Connector {
    val flow = MutableStateFlow<ConnFlow>(ConnFlow.Idle)

    @Volatile var network: Network? = null
        private set

    /** The last offer we tried, so "Try again" can repeat it without scanning / typing again. */
    @Volatile var lastOffer: Offer? = null
        private set

    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var watcher: Job? = null
    private var wifiCb: ConnectivityManager.NetworkCallback? = null
    @Volatile private var retryJoin = false
    /** Where the host was found (gateway or discovered on the Wi-Fi); reset for every new attempt. */
    @Volatile private var found: String? = null

    @Volatile var viaDevice = false
    /** A Bluetooth link is being made / is in use for the current session. */
    @Volatile var btActive = false
        private set
    @Volatile private var viaBt = false
    @Volatile private var btPort = 0
    /** How the current (or last) session is linked. */
    @Volatile var linkUsed: LinkKind? = null
        private set
    /** Why the last attempt failed, when known. */
    @Volatile var detail: Why? = null
        private set
    /** An address already confirmed to answer with the right code during [resolveIp]. */
    @Volatile private var verified: String? = null

    fun init(ctx: Context) { app = ctx.applicationContext }

    /** Called right before the secure connection permission prompt so the UI can already show progress. */
    fun markStarting(host: String?, via: Boolean) {
        viaDevice = via
        flow.value = ConnFlow.Working(if (via) Stage.REQUEST else Stage.WIFI, host)
    }

    fun failExternal(e: ConnError) = fail(e)

    private val ctx get() = app!!
    private val cm get() = ctx.getSystemService(ConnectivityManager::class.java)

    fun connectDevice(d: NearbyDevice, handle: android.bluetooth.BluetoothDevice) = begin(d.name) {
        flow.value = ConnFlow.Working(Stage.REQUEST, d.name)
        when (val r = BleClient.requestOffer(ctx, handle, Net.deviceName(ctx))) {
            is BleResult.Offer -> Pairing.parse(r.uri)?.copy(name = d.name, btAddr = handle.address) ?: return@begin fail(ConnError.BAD_QR)
            BleResult.Denied -> return@begin fail(ConnError.DENIED)
            BleResult.Failed -> return@begin fail(ConnError.BLE)
        }.let { pipeline(it) }
    }

    fun connectOffer(o: Offer) = begin(o.name) { pipeline(o) }

    fun connectCode(code: String) = begin(null) {
        pipeline(Offer(null, code))
    }

    /** The user pressed "try joining again" in the Wi-Fi guide (after fixing the hotspot / password). */
    fun retryWifiJoin() { retryJoin = true }

    /** Cancels whatever is running (also while waiting for the user to join Wi-Fi) and disconnects. */
    fun cancel() {
        job?.cancel()
        watcher?.cancel()
        releaseNetwork()
        closeBt()
        ClientTunnelService.stop(ctx)
        flow.value = ConnFlow.Idle
    }

    private fun closeBt() {
        runCatching { BtLinkClient.close() }
        btActive = false; viaBt = false; btPort = 0
    }

    fun disconnect() = cancel()

    /** A receive session is running or connecting (so this phone can't start sharing at the same time). */
    fun isBusy(): Boolean = flow.value is ConnFlow.Working || flow.value is ConnFlow.NeedWifi || flow.value is ConnFlow.Done

    fun reset() { if (flow.value is ConnFlow.Failed) flow.value = ConnFlow.Idle }

    private fun begin(host: String?, block: suspend () -> Unit) {
        val prev = job
        prev?.cancel(); watcher?.cancel()
        retryJoin = false
        found = null; verified = null
        closeBt(); linkUsed = null; detail = null
        flow.value = ConnFlow.Working(Stage.WIFI, host)
        job = scope.launch {
            // the previous attempt must be fully stopped first, otherwise two pipelines could fight over Wi-Fi and the tunnel
            try { prev?.join(); block() } catch (_: CancellationException) { } catch (_: Throwable) { fail(ConnError.UNREACHABLE) }
        }
    }

    private fun fail(e: ConnError) {
        releaseNetwork()
        closeBt()
        ir.mrpc.hotshare.core.AppLog.i("connect failed: $e ${detail ?: ""}")
        flow.value = ConnFlow.Failed(e)
    }

    private fun releaseNetwork() {
        found = null
        wifiCb?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        wifiCb = null
        network = null
        runCatching { cm.bindProcessToNetwork(null) }
    }

    private fun bindToWifi(): Boolean {
        val n = Net.wifiNetwork(ctx) ?: return false
        network = n
        runCatching { cm.bindProcessToNetwork(n) }
        return true
    }

    private suspend fun pipeline(offer: Offer) {
        lastOffer = offer
        val host = offer.name
        val port = Pairing.portFor(offer.code)
        val user = Pairing.userFor(Net.deviceName(ctx))
        val expected = offer.ssid?.takeIf { it.isNotBlank() }
        val hasKey = expected != null && !offer.psk.isNullOrEmpty()
        val only = Prefs.rxMethod
        val hasBtOption = only in listOf("", "bt") && offer.psm != null && offer.btAddr != null && BtLinkProto.supported()
        flow.value = ConnFlow.Working(Stage.WIFI, host)
        releaseNetwork()
        closeBt(); linkUsed = null; detail = null; verified = null

        var ip: String? = null
        var res = Socks5Probe.Result.UNREACHABLE
        var reason = WifiReason.NOT_CONNECTED
        var autoTried = false
        var kind = LinkKind.WIFI

        /** No Wi-Fi client link, but this phone shares a cable (USB tethering) or hotspot: a computer on that link is the host. */
        suspend fun tryTether(tries: Int, stage: Boolean): Boolean {
            val me = Net.hotspotIp() ?: return false
            if (stage) flow.value = ConnFlow.Working(Stage.VERIFY, host)
            ip = offer.ip ?: found ?: discoverOn(me, port, offer.code, user)
            found = ip
            res = ip?.let { probeRetry(it, port, offer.code, user, tries) } ?: Socks5Probe.Result.UNREACHABLE
            if (res == Socks5Probe.Result.UNREACHABLE) { reason = WifiReason.NOT_HOST; return false }
            kind = if (Net.usbTetherActive()) LinkKind.USB else LinkKind.HOTSPOT
            return true
        }

        /** Is the host reachable on the Wi-Fi the phone is on now? (checked by reaching it, not only by name) */
        suspend fun tryCurrentWifi(tries: Int, stage: Boolean): Boolean {
            if (!Net.isWifiConnected(ctx)) return tryTether(tries, stage)
            val cur = Net.currentSsid(ctx)
            // A different Wi-Fi name than the host's hotspot is only a problem when the host has no Wi-Fi address to offer:
            // with one, "both phones on the same Wi-Fi" is exactly the case that needs no hotspot at all.
            if (expected != null && cur != null && cur != expected && (offer.lan == null || only == "hotspot")) {
                // Another Wi-Fi than the host's hotspot. The name the host sent can be a guess, so the host's likely address
                // (this network's gateway) gets one quick look; nothing else on this network is asked.
                val gw = Net.gatewayIp(ctx)
                val quick = if (gw != null && bindToWifi()) probe(gw, port, offer.code, user) else Socks5Probe.Result.UNREACHABLE
                if (quick == Socks5Probe.Result.UNREACHABLE) { releaseNetwork(); reason = WifiReason.WRONG_NETWORK; return false }
                ip = gw; found = gw; verified = if (quick == Socks5Probe.Result.OK) gw else null
                res = quick; kind = LinkKind.HOTSPOT
                return true
            }
            if (!bindToWifi()) return false
            if (stage) flow.value = ConnFlow.Working(Stage.VERIFY, host)
            ip = resolveIp(offer, port, user)
            res = ip?.let { if (it == verified) Socks5Probe.Result.OK else probeRetry(it, port, offer.code, user, tries) } ?: Socks5Probe.Result.UNREACHABLE
            if (res == Socks5Probe.Result.UNREACHABLE) { releaseNetwork(); reason = WifiReason.NOT_HOST; return false }
            kind = if (expected != null && cur == expected) LinkKind.HOTSPOT else LinkKind.WIFI
            return true
        }

        // 1) The same network (both phones on one Wi-Fi, or a computer on it): fastest, nothing to switch on.
        if (only != "bt" && !tryCurrentWifi(if (hasBtOption) 1 else 3, true) && !Net.isWifiConnected(ctx) && !Net.hasTetherLink()) reason = WifiReason.NOT_CONNECTED

        // 2) Bluetooth: needs no network at all, and the phone keeps its own Wi-Fi / mobile data untouched.
        if (res == Socks5Probe.Result.UNREACHABLE && hasBtOption) {
            when (tryBluetooth(offer, host)) {
                BtResult.OK -> { ip = "127.0.0.1"; res = Socks5Probe.Result.OK; viaBt = true; kind = LinkKind.BLUETOOTH }
                BtResult.WRONG_CODE -> return fail(ConnError.WRONG_CODE)
                BtResult.NOT_APPROVED -> return fail(ConnError.DENIED)
                BtResult.FAILED -> { /* fall through to the hotspot way */ }
            }
        }

        if (only == "bt" && res == Socks5Probe.Result.UNREACHABLE) return fail(ConnError.BT_LOST)

        // 3) The host's hotspot (joined automatically when name + password are known) or a cable: guide the user and wait
        while (res == Socks5Probe.Result.UNREACHABLE) {
            if (hasKey && !autoTried) {
                autoTried = true
                flow.value = ConnFlow.Working(Stage.WIFI, host)
                if (joinWifi(expected!!, offer.psk.orEmpty())) {
                    if (tryCurrentWifiAfterJoin(offer, port, user, host)) { ip = resolveIp(offer, port, user); res = Socks5Probe.Result.OK; kind = LinkKind.HOTSPOT; break }
                    reason = WifiReason.NOT_HOST; releaseNetwork()
                } else reason = WifiReason.JOIN_FAILED
            }
            // wait here (the UI shows the hotspot name + a button to the phone's Wi-Fi settings); keep checking by ourselves
            var need = ConnFlow.NeedWifi(expected, offer.psk?.takeIf { it.isNotEmpty() }, reason, Net.currentSsid(ctx), host)
            flow.value = need
            var waited = 0
            while (res == Socks5Probe.Result.UNREACHABLE) {
                delay(1500)
                if (retryJoin) { retryJoin = false; autoTried = false; break }
                val cur = if (Net.isWifiConnected(ctx)) Net.currentSsid(ctx) else null
                if (cur != need.current) { need = need.copy(current = cur); flow.value = need }
                if (!Net.isWifiConnected(ctx) && Net.hasTetherLink()) {
                    val savedReason = reason
                    if (tryCurrentWifi(1, false)) break
                    reason = savedReason
                    if (need.reason != reason) { need = need.copy(reason = reason); flow.value = need }
                } else if (Net.isWifiConnected(ctx)) {
                    waited++
                    // one quick check per tick; a failed check is quiet (the guide stays on screen)
                    val savedReason = reason
                    if (tryCurrentWifi(1, false)) break
                    reason = savedReason
                    if (need.reason != reason) { need = need.copy(reason = reason); flow.value = need }
                }
            }
        }
        when (res) {
            Socks5Probe.Result.WRONG_CODE -> return fail(ConnError.WRONG_CODE)
            Socks5Probe.Result.UNREACHABLE -> return fail(ConnError.UNREACHABLE)
            Socks5Probe.Result.OK -> {}
        }

        // 4) Tunnel
        flow.value = ConnFlow.Working(Stage.TUNNEL, host)
        ClientTunnelService.state.value = ClientState.Connecting
        if (viaBt) ClientTunnelService.start(ctx, ip!!, offer.code, btPort, true) else ClientTunnelService.start(ctx, ip!!, offer.code)
        val end = withTimeoutOrNull(25_000) {
            ClientTunnelService.state.first { it is ClientState.Connected || it is ClientState.Error || it is ClientState.Idle }
        }
        when (end) {
            is ClientState.Connected -> {
                Prefs.rememberLast(Pairing.toUri(if (viaBt) offer.copy(btAddr = null) else offer.copy(ip = ip)), host)
                linkUsed = kind
                flow.value = ConnFlow.Done(host)
                watch()
            }
            is ClientState.Error -> { detail = ClientTunnelService.lastDetail; fail(end.kind) }
            is ClientState.Idle -> { detail = ClientTunnelService.lastDetail ?: Why.LICENSE; fail(ConnError.ENGINE) }
            else -> { ClientTunnelService.stop(ctx); detail = ClientTunnelService.lastDetail ?: Why.NO_ANSWER; fail(ConnError.ENGINE) }
        }
    }

    /** Opens the Bluetooth link to the host (3 tries: the first LE connection of a phone often needs a second go). */
    private suspend fun tryBluetooth(o: Offer, host: String?): BtResult {
        val addr = o.btAddr ?: return BtResult.FAILED
        val psm = o.psm ?: return BtResult.FAILED
        if (!BtLinkProto.supported() || !Net.bluetoothOn(ctx) || !Perms.has(ctx, Perms.bleClient())) return BtResult.FAILED
        val dev = runCatching { ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.getRemoteDevice(addr) }.getOrNull()
            ?: return BtResult.FAILED
        btActive = true
        flow.value = ConnFlow.Working(Stage.BT, host)
        var r = BtResult.FAILED
        for (i in 0 until 3) {
            r = BtLinkClient.connect(dev, psm, Prefs.deviceId, Net.deviceName(ctx), o.code)
            if (r != BtResult.FAILED) break
            delay(800)
        }
        if (r == BtResult.OK) {
            btPort = BtLinkClient.port
            if (btPort <= 0) { closeBt(); return BtResult.FAILED }
        } else btActive = false
        return r
    }

    /** After an automatic join the network is already bound; just verify the host. */
    private suspend fun tryCurrentWifiAfterJoin(offer: Offer, port: Int, user: String, host: String?): Boolean {
        flow.value = ConnFlow.Working(Stage.VERIFY, host)
        val ip = resolveIp(offer, port, user) ?: return false
        return probeRetry(ip, port, offer.code, user, 3) != Socks5Probe.Result.UNREACHABLE
    }

    private fun watch() {
        watcher?.cancel()
        watcher = scope.launch {
            ClientTunnelService.state.collect { s ->
                when (s) {
                    is ClientState.Error -> { releaseNetwork(); detail = ClientTunnelService.lastDetail; closeBt(); flow.value = ConnFlow.Failed(s.kind); watcher?.cancel() }
                    ClientState.Idle -> { if (flow.value is ConnFlow.Done) { releaseNetwork(); closeBt(); flow.value = ConnFlow.Idle }; watcher?.cancel() }
                    else -> {}
                }
            }
        }
    }

    private suspend fun probe(ip: String, port: Int, code: String, user: String) =
        withContext(Dispatchers.IO) { Socks5Probe.test(ip, port, code, user, 2500) }

    /**
     * Right after joining, DHCP / the host's proxy may need a moment. A single failed probe used to send the
     * user back to the password page even though Wi-Fi was connected, so retry a few times first.
     */
    private suspend fun probeRetry(ip: String, port: Int, code: String, user: String, tries: Int = 3): Socks5Probe.Result {
        var r = Socks5Probe.Result.UNREACHABLE
        repeat(tries) { i ->
            r = probe(ip, port, code, user)
            if (r != Socks5Probe.Result.UNREACHABLE) return r
            if (i < tries - 1) delay(800)
        }
        return r
    }

    /**
     * Where is the host? 1) the address from the QR / link, 2) the Wi-Fi gateway (a phone's hotspot),
     * 3) any device on the same Wi-Fi that answers on the code's port (a computer on the home Wi-Fi).
     */
    private suspend fun resolveIp(o: Offer, port: Int, user: String): String? {
        // the host's Wi-Fi address first (both phones on the same Wi-Fi), then its hotspot address
        val cands = listOfNotNull(o.lan, o.ip).distinct()
        for (c in cands) {
            val r = withContext(Dispatchers.IO) { Socks5Probe.test(c, port, o.code, user, 1200) }
            if (r == Socks5Probe.Result.OK) { found = c; verified = c; return c }
            if (r == Socks5Probe.Result.WRONG_CODE) { found = c; return c }
        }
        if (cands.isNotEmpty()) return cands.first()      // not answering yet: the caller retries (DHCP / host still starting)
        found?.let { return it }
        val gw = network?.let { Net.gatewayOf(ctx, it) } ?: Net.gatewayIp(ctx)
        if (gw != null && probe(gw, port, o.code, user) != Socks5Probe.Result.UNREACHABLE) { found = gw; return gw }
        val d = discover(port, o.code, user)
        if (d != null) found = d
        return d ?: gw
    }

    /** Looks for the host on this phone's own /24 network. Only a HotShare host with this code's port answers the SOCKS5 handshake. */
    private suspend fun discover(port: Int, code: String, user: String): String? {
        val n = network ?: Net.wifiNetwork(ctx) ?: return null
        val me = Net.ipv4Of(ctx, n) ?: return null
        return discoverOn(me, port, code, user)
    }

    /** Scans the /24 around [me] (this phone's own address on the Wi-Fi, or on the USB / hotspot link). */
    private suspend fun discoverOn(me: String, port: Int, code: String, user: String): String? {
        val parts = me.split('.')
        if (parts.size != 4) return null
        val base = parts[0] + "." + parts[1] + "." + parts[2]
        val mine = parts[3].toIntOrNull() ?: return null
        val gate = Semaphore(48)
        return coroutineScope {
            val jobs = (1..254).filter { it != mine }.map { last ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val candidate = "$base.$last"
                        if (Socks5Probe.test(candidate, port, code, user, 800) != Socks5Probe.Result.UNREACHABLE) candidate else null
                    }
                }
            }
            jobs.awaitAll().filterNotNull().firstOrNull()
        }
    }

    private suspend fun joinWifi(ssid: String, psk: String): Boolean {
        releaseNetwork()
        return if (Build.VERSION.SDK_INT >= 29) joinSpecifier(ssid, psk) else joinLegacy(ssid, psk)
    }

    private suspend fun joinSpecifier(ssid: String, psk: String): Boolean {
        val n = withTimeoutOrNull(40_000) {
            suspendCancellableCoroutine<Network?> { cont ->
                val spec = WifiNetworkSpecifier.Builder().setSsid(ssid)
                    .apply { if (psk.length >= 8) setWpa2Passphrase(psk) }.build()
                val req = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(spec)
                    .build()
                val cb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(n: Network) { if (cont.isActive) cont.resumeWith(Result.success(n)) }
                    override fun onUnavailable() { if (cont.isActive) cont.resumeWith(Result.success(null)) }
                }
                wifiCb = cb
                cm.requestNetwork(req, cb)
                cont.invokeOnCancellation { runCatching { cm.unregisterNetworkCallback(cb) } }
            }
        }
        if (n == null) { releaseNetwork(); return false }
        // wait for DHCP
        var waited = 0
        while (waited < 25 && !Net.hasIpv4(ctx, n)) { delay(200); waited++ }
        network = n
        runCatching { cm.bindProcessToNetwork(n) }
        return true
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private suspend fun joinLegacy(ssid: String, psk: String): Boolean {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        return try {
            val conf = WifiConfiguration().apply {
                SSID = "\"$ssid\""
                if (psk.isEmpty()) allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE) else preSharedKey = "\"$psk\""
            }
            if (!wm.isWifiEnabled) wm.isWifiEnabled = true
            val id = wm.addNetwork(conf)
            if (id < 0) return false
            wm.disconnect(); wm.enableNetwork(id, true); wm.reconnect()
            val ok = withTimeoutOrNull(30_000) {
                while (true) {
                    val cur = wm.connectionInfo?.ssid?.trim('"')
                    if (cur == ssid && Net.gatewayIp(ctx) != null && Net.isWifiConnected(ctx)) break
                    delay(500)
                }
                true
            } ?: false
            if (ok) { network = Net.wifiNetwork(ctx); network?.let { runCatching { cm.bindProcessToNetwork(it) } } }
            ok
        } catch (_: Exception) { false }
    }
}
