package ir.mrpc.hotshare.host

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import ir.mrpc.hotshare.MainActivity
import ir.mrpc.hotshare.R
import ir.mrpc.hotshare.ble.BleHost
import ir.mrpc.hotshare.ble.BtLinkHost
import ir.mrpc.hotshare.ble.BtLinkProto
import ir.mrpc.hotshare.core.AppLog
import ir.mrpc.hotshare.core.License
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Offer
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.core.Strings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.withLock

enum class ApMode { NONE, SYSTEM, LOCAL }

/** Exact state of "can nearby phones see me over Bluetooth?" so the UI never has to guess. */
enum class BleState {
    UNSUPPORTED,    // this phone cannot be discovered over Bluetooth LE (QR / code still work)
    NO_PERMISSION,  // Bluetooth permission not granted
    BT_OFF,         // Bluetooth is switched off
    STARTING,       // switched on, starting to advertise
    ON              // visible to nearby phones
}

data class HostInfo(
    val running: Boolean = false,
    val clients: Int = 0,
    val devices: List<ClientInfo> = emptyList(),
    val up: Long = 0,
    val down: Long = 0,
    val error: String? = null,
    val ip: String? = null,
    val ssid: String? = null,
    val psk: String? = null,
    val ap: ApMode = ApMode.NONE,
    val apFailed: Boolean = false,
    val ble: Boolean = false,
    val bleState: BleState = BleState.BT_OFF,
    val vpn: Boolean = false,
    /** This phone's address on the Wi-Fi it is connected to (sharing over a normal Wi-Fi, e.g. to a computer). */
    val lanIp: String? = null,
    /** The phone reports a high temperature: sharing is slowed down by the system, the user should cool it. */
    val hot: Boolean = false,
    /** Channel number of the Bluetooth data link while it is listening (null = no Bluetooth link). */
    val btPsm: Int? = null,
    /** Receivers currently connected over Bluetooth. */
    val btLinks: Int = 0
)

enum class ApprovalChoice { DENY, ONCE, ALWAYS }

class ApprovalRequest(
    val name: String,
    val canRemember: Boolean,
    val result: CompletableDeferred<ApprovalChoice> = CompletableDeferred()
)

class HostService : Service() {
    companion object {
        val state = MutableStateFlow(HostInfo())
        val pending = MutableStateFlow<ApprovalRequest?>(null)
        /** Live traffic breakdown (images / video / downloads ...) of the current or last sharing session. */
        val traffic = MutableStateFlow<TrafficStats.Snapshot?>(null)
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        private const val CH = "share"
        private const val CH_ASK = "ask"

        fun start(ctx: Context) {
            val i = Intent(ctx, HostService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, HostService::class.java).setAction(ACTION_STOP))
        }

        @Volatile private var live: Socks5Server? = null

        /** Sets (and remembers) speed / data limit / priority / block for one device. */
        fun setRule(id: String, rule: DeviceRule) { Prefs.saveRule(id, rule); live?.setRule(id, rule) }
        fun ruleOf(id: String): DeviceRule = Prefs.deviceRules()[id] ?: DeviceRule()
        fun kick(id: String) { live?.kick(id) }
        fun setGlobalLimitKb(kb: Int) { Prefs.globalLimitKb = kb; Prefs.save(); live?.setGlobalLimit(kb * 1024L) }
        @Volatile private var forceHotspot = false
        /** The user asked for a hotspot even though Wi-Fi / Bluetooth are available (the app makes one by itself, name + password go to the receiver). */
        fun requestHotspot() { forceHotspot = true }

        /** Last events of the sharing engine (no codes, no traffic content) for the diagnostic report. */
        fun eventLog(): List<String> = live?.eventLog().orEmpty()

        /** Offer that is shown as QR code and handed to approved devices. */
        fun currentOffer(ctx: Context): Offer {
            val s = state.value
            // sharing over a normal Wi-Fi: the saved hotspot name/password must not be put in the QR (it would send others to the wrong network)
            val wifiOnly = s.ap == ApMode.NONE && s.lanIp != null && s.ip == s.lanIp
            val m = Prefs.method
            return Offer(
                ip = if (m == "bt") null else s.ip ?: Net.hotspotIp(),
                code = Prefs.code,
                ssid = if (wifiOnly || m == "bt" || m == "usb") null else s.ssid?.takeIf { it.isNotEmpty() } ?: Prefs.apSsid.takeIf { it.isNotEmpty() },
                psk = if (wifiOnly || m == "bt" || m == "usb") null else s.psk?.takeIf { it.isNotEmpty() } ?: Prefs.apPsk.takeIf { it.isNotEmpty() },
                name = Net.deviceName(ctx),
                lan = s.lanIp.takeIf { m == "" || m == "wifi" },
                psm = s.btPsm
            )
        }
    }

    private var server: Socks5Server? = null
    private var discovery: DiscoveryResponder? = null
    private var mcast: WifiManager.MulticastLock? = null
    private var ble: BleHost? = null
    private var btLink: BtLinkHost? = null
    private var lastBtLinkTry = 0L
    private var vpnCache = false
    private var vpnCacheAt = 0L
    private var lohs: WifiManager.LocalOnlyHotspotReservation? = null
    private var lohsSsid: String? = null
    private var lohsPsk: String? = null
    private var lohsFailed = false
    private var lohsStarting = false
    private var wake: PowerManager.WakeLock? = null
    private var scope: CoroutineScope? = null
    private var lastBleTry = 0L
    private var lastNotifCount = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannels()
        startForeground(1, buildNotification())
        launch()
        return START_STICKY
    }

    private fun launch() {
        stopWork()
        // the real gate is Bazaar's own subscription record (see License): no answer / trial over = nothing starts
        if (!License.allowed()) {
            state.value = HostInfo(error = Strings.system().gateMsg(License.gate))
            stopForeground(true); stopSelf()
            return
        }
        License.setInUse(true)
        traffic.value = null
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = sc
        val code = Prefs.code
                val srv = Socks5Server(
            code, Pairing.portFor(code),
            ServerConfig(maxDevices = Prefs.maxDevices, allowPrivate = Prefs.allowPrivate, approvalTimeoutMs = 130_000),
            approve = { id, name, ip -> runBlocking { ask(if (id == ip) null else id, name) } },
            // "secure connection only": nothing leaves the phone while its secure connection is off
            exitAllowed = { Prefs.shareScope != "vpn" || vpnNow() }
        )
        Prefs.deviceRules().forEach { (id, r) -> srv.setRule(id, r) }
        srv.setGlobalLimit(Prefs.globalLimitKb * 1024L)
        try {
            srv.start()
        } catch (e: Exception) {
            // most often: the port derived from the code is used by another app -> the UI offers "new code"
            stopWork()
            state.value = HostInfo(error = e.message ?: "bind failed")
            stopForeground(true)
            stopSelf()
            return
        }
        server = srv
        live = srv
        AppLog.i("sharing started")
        discovery = DiscoveryResponder({ Pairing.portFor(Prefs.code) }, { Net.deviceName(applicationContext) }, { if (License.subscribed) "P" else "F" }, id = { Prefs.deviceId }).also { it.start() }
        // some phones drop broadcast packets while the screen is off unless a multicast lock is held
        runCatching {
            mcast = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("hotshare").apply { setReferenceCounted(false); acquire() }
        }
        state.value = HostInfo(running = true)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hotshare:host").apply { setReferenceCounted(false); acquire(30 * 60 * 1000L) }
        var lastWake = System.currentTimeMillis()
        var lastCounted = 0L

        sc.launch {
            while (isActive) {
                // the wake lock is short-lived and renewed, so a crashed loop can never keep the CPU awake for hours
                if (System.currentTimeMillis() - lastWake > 10 * 60 * 1000L) { lastWake = System.currentTimeMillis(); wake?.acquire(30 * 60 * 1000L) }
                manageBle(sc)
                manageBtLink()
                val sysIp = Net.hotspotIp().takeIf { lohs == null }
                val sysOn = sysIp != null
                // The app's own hotspot is only the third way: not when this phone is on a Wi-Fi (both phones can use that
                // one) and not when the Bluetooth link already works - unless the user asks for it.
                val onWifi = Net.wifiIp(this@HostService) != null
                val btReady = btLink?.psm != null
                val wantHotspot = forceHotspot
                if (!sysOn && lohs == null && !lohsFailed && !lohsStarting && wantHotspot) maybeStartLohs()
                val ap = when {
                    lohs != null -> ApMode.LOCAL
                    sysOn -> ApMode.SYSTEM
                    else -> ApMode.NONE
                }
                // no hotspot: share over the Wi-Fi the phone is already on (a computer / phone on the same Wi-Fi can reach us there)
                val lan = Net.wifiIp(this@HostService)
                val wifiOnly = ap == ApMode.NONE && lan != null
                val ip = if (ap == ApMode.LOCAL) Net.hotspotIp() else (sysIp ?: lan)
                val ssid = if (wifiOnly) null else if (ap == ApMode.LOCAL) lohsSsid
                    else (if (ap == ApMode.SYSTEM) Net.hotspotSsidGuess(this@HostService) else null) ?: Prefs.apSsid.takeIf { it.isNotEmpty() }
                val psk = if (wifiOnly) null else if (ap == ApMode.LOCAL) lohsPsk else Prefs.apPsk.takeIf { it.isNotEmpty() }
                val devices = srv.clients()
                state.value = state.value.copy(
                    running = true, clients = devices.size, devices = devices, up = srv.up.get(), down = srv.down.get(),
                    ip = ip, ssid = ssid, psk = psk, ap = ap, apFailed = lohsFailed && ap == ApMode.NONE,
                    ble = ble?.isAdvertising == true, bleState = bleState(), vpn = Net.isVpnActive(this@HostService), lanIp = lan,
                    hot = isHot(), btPsm = btLink?.psm, btLinks = btLink?.linkCount ?: 0
                )
                // 300 MB free trial: counted while actually sharing; Bazaar is asked again every few seconds by License
                License.addUsage((srv.up.get() + srv.down.get() - lastCounted).coerceAtLeast(0))
                lastCounted = srv.up.get() + srv.down.get()
                srv.stats.noteSpeed(devices.sumOf { it.downBps })
                traffic.value = srv.stats.snapshot()
                if (!License.allowed()) {
                    AppLog.i("license gate closed (${License.gate}), stopping")
                    state.value = HostInfo(error = Strings.system().gateMsg(License.gate))
                    stopWork(); stopForeground(true); stopSelf()
                    return@launch
                }
                warnQuota(devices)
                if (devices.size != lastNotifCount) {
                    lastNotifCount = devices.size
                    runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(1, buildNotification(devices.size)) }
                }
                delay(if (Prefs.lowPower) 3000L else 1000L)
            }
        }
    }

    private fun bleState(): BleState = when {
        !Net.bleAdvertiseSupported(this) -> BleState.UNSUPPORTED
        !Perms.has(this, Perms.bleHost()) -> BleState.NO_PERMISSION
        !Net.bluetoothOn(this) -> BleState.BT_OFF
        ble?.isAdvertising == true -> BleState.ON
        else -> BleState.STARTING
    }

    /**
     * Keeps Bluetooth visibility in sync with reality: starts advertising as soon as Bluetooth / the permission
     * becomes available (even after sharing already started) and stops it when Bluetooth is switched off.
     */
    private fun manageBle(sc: CoroutineScope) {
        when (bleState()) {
            BleState.UNSUPPORTED, BleState.NO_PERMISSION -> { ble?.stop(); ble = null }
            BleState.BT_OFF -> { ble?.stop(); ble = null; lastBleTry = 0L }
            BleState.STARTING, BleState.ON -> {
                val b = ble
                val stuck = b != null && !b.isAdvertising && System.currentTimeMillis() - lastBleTry > 8_000
                if (b == null || stuck) {
                    if (System.currentTimeMillis() - lastBleTry > 3_000) { lastBleTry = System.currentTimeMillis(); startBle(sc) }
                }
            }
        }
    }

    /** Secure connection on this phone right now (cached for a moment: asked for every connection). */
    private fun vpnNow(): Boolean {
        val t = System.currentTimeMillis()
        if (t - vpnCacheAt > 1_500) { vpnCache = Net.isVpnActive(this); vpnCacheAt = t }
        return vpnCache
    }

    /** Keeps the Bluetooth data link (LE L2CAP channel) listening while Bluetooth is on and allowed. */
    private fun manageBtLink() {
        val can = BtLinkProto.supported() && Net.hasBluetoothHardware(this) && Net.bluetoothOn(this) && Perms.has(this, Perms.bleHost())
        if (!can || Prefs.method !in listOf("", "bt")) { btLink?.stop(); btLink = null; lastBtLinkTry = 0L; return }
        if (btLink == null && System.currentTimeMillis() - lastBtLinkTry > 5_000) {
            lastBtLinkTry = System.currentTimeMillis()
            val l = BtLinkHost(
                applicationContext, { Pairing.portFor(Prefs.code) }, { Prefs.code },
                allowed = { id -> Prefs.autoApprove || Prefs.isTrusted(id) || server?.isAllowed(id) == true }
            )
            if (l.start()) btLink = l
        }
    }

    private fun startBle(sc: CoroutineScope) {
        ble?.stop(); ble = null
        val b = BleHost(
            ctx = applicationContext,
            scope = sc,
            name = { Net.deviceName(applicationContext) },
            deviceId = { Prefs.deviceId },
            offer = { Pairing.toUri(currentOffer(applicationContext)) },
            ask = { id, who -> ask(id, who) }
        )
        if (b.start()) ble = b
    }

    private suspend fun ask(id: String?, who: String): Boolean {
        if (Prefs.autoApprove) return true
        if (id != null && Prefs.isTrusted(id)) { server?.allow(id); return true }      // "always allow" was chosen for this device before
        // one question at a time: a second device waits its turn instead of overwriting the dialog of the first
        return askLock.withLock {
            val req = ApprovalRequest(who, canRemember = id != null)
            pending.value = req
            notifyAsk(who)
            val choice = withTimeoutOrNull(60_000) { req.result.await() } ?: ApprovalChoice.DENY
            if (pending.value === req) pending.value = null
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(2)
            if (choice == ApprovalChoice.ALWAYS && id != null) Prefs.trust(id, who)
            val ok = choice != ApprovalChoice.DENY
            if (ok && id != null) server?.allow(id)
            ok
        }
    }
    private val askLock = kotlinx.coroutines.sync.Mutex()

    @SuppressLint("MissingPermission")
    private fun maybeStartLohs() {
        if (Build.VERSION.SDK_INT < 26 || !Perms.has(this, Perms.hotspot())) { lohsFailed = true; return }
        lohsStarting = true
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        try {
            wm.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                    lohs = r
                    readCreds(r)
                    lohsStarting = false
                }
                override fun onStopped() { lohs = null; lohsSsid = null; lohsPsk = null; lohsStarting = false }
                override fun onFailed(reason: Int) { lohs = null; lohsFailed = true; lohsStarting = false }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            lohsFailed = true; lohsStarting = false
        }
    }

    @Suppress("DEPRECATION")
    private fun readCreds(r: WifiManager.LocalOnlyHotspotReservation) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                val c = r.softApConfiguration
                lohsSsid = c.ssid; lohsPsk = c.passphrase
            } else {
                val c = r.wifiConfiguration
                lohsSsid = c?.SSID; lohsPsk = c?.preSharedKey
            }
            lohsSsid = lohsSsid?.trim('"'); lohsPsk = lohsPsk?.trim('"')
        }
    }

    private fun stopWork() {
        scope?.cancel(); scope = null
        ble?.stop(); ble = null
        btLink?.stop(); btLink = null
        server?.stop(); server = null; live = null
        AppLog.i("sharing stopped")
        discovery?.stop(); discovery = null
        mcast?.let { if (it.isHeld) it.release() }; mcast = null
        wake?.let { if (it.isHeld) it.release() }; wake = null
    }

    private fun shutdown(keepError: Boolean = false) {
        stopWork()
        runCatching { lohs?.close() }
        lohs = null; lohsSsid = null; lohsPsk = null; lohsFailed = false; lohsStarting = false; forceHotspot = false
        pending.value?.result?.complete(ApprovalChoice.DENY); pending.value = null
        if (!(keepError && state.value.error != null)) state.value = HostInfo()
    }

    override fun onDestroy() {
        shutdown(keepError = true)
        super.onDestroy()
    }

    private val warned = HashSet<String>()

    /** Notifies once per device when it is close to its data limit (can be switched off in Settings). */
    private fun warnQuota(devices: List<ClientInfo>) {
        if (Prefs.quietWarnings) return
        for (d in devices) {
            if ((d.nearQuota || d.overQuota) && warned.add(d.id + d.quota + d.overQuota)) {
                val s = Strings.system()
                val n = NotificationCompat.Builder(this, CH_ASK)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(d.name)
                    .setContentText(if (d.overQuota) s.quotaReached else s.quotaNear)
                    .setContentIntent(openApp()).setAutoCancel(true).build()
                runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(3 + (d.id.hashCode() and 0xff), n) }
            }
        }
    }

    private fun isHot(): Boolean = Build.VERSION.SDK_INT >= 29 &&
        runCatching { (getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE }.getOrDefault(false)

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH, if (Strings.system().fa) "اشتراک‌گذاری" else "Sharing", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_ASK, if (Strings.system().fa) "درخواست‌های اتصال" else "Connection requests", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildNotification(clients: Int = 0): Notification {
        val s = Strings.system()
        val stop = PendingIntent.getService(
            this, 1, Intent(this, HostService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(s.notifTitle)
            .setContentText(if (clients > 0) s.notifConnected(clients) else s.notifText)
            .setContentIntent(openApp())
            .addAction(0, s.notifStop, stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun notifyAsk(who: String) {
        val s = Strings.system()
        val n = NotificationCompat.Builder(this, CH_ASK)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(s.notifAskTitle)
            .setContentText("$who ${s.approveBody}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(2, n) }
    }
}
