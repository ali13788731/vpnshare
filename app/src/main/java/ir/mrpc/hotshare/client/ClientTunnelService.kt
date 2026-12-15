package ir.mrpc.hotshare.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import androidx.core.app.NotificationCompat
import ir.mrpc.hotshare.R
import ir.mrpc.hotshare.core.AppLog
import ir.mrpc.hotshare.core.License
import ir.mrpc.hotshare.core.Strings
import android.content.Context
import android.content.Intent
import android.net.Network
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import hev.htproxy.TProxyService
import ir.mrpc.hotshare.MainActivity
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Pairing
import ir.mrpc.hotshare.ble.BtLinkClient
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

sealed class ClientState {
    data object Idle : ClientState()
    data object Connecting : ClientState()
    data class Connected(val since: Long) : ClientState()
    data class Error(val kind: ConnError) : ClientState()
}

class ClientTunnelService : VpnService() {
    companion object {
        val state = MutableStateFlow<ClientState>(ClientState.Idle)
        val up = MutableStateFlow(0L)
        val down = MutableStateFlow(0L)
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        /** Why the last attempt ended, in plain words for the failure page and the diagnostic report (never contains the code). */
        @Volatile var lastDetail: Why? = null

        /** [port] <= 0: derived from the code (Wi-Fi). [bt]: the host is reached through the local Bluetooth bridge at 127.0.0.1:[port]. */
        fun start(ctx: Context, ip: String, code: String, port: Int = -1, bt: Boolean = false) {
            lastDetail = null
            ctx.startService(
                Intent(ctx, ClientTunnelService::class.java).setAction(ACTION_START)
                    .putExtra("ip", ip).putExtra("code", code).putExtra("port", port).putExtra("bt", bt)
            )
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, ClientTunnelService::class.java).setAction(ACTION_STOP))
        }
    }

    private val lock = Any()
    private var tun: ParcelFileDescriptor? = null
    private var nativeStarted = false
    @Volatile private var running = false
    private var worker: Thread? = null
    private var wake: PowerManager.WakeLock? = null
    @Volatile private var wantRun = false
    @Volatile private var lastFail: ConnError? = null
    @Volatile private var reachedConnected = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                wantRun = false
                worker?.interrupt()
                Thread {
                    teardown()
                    state.value = ClientState.Idle
                    stopForegroundCompat()
                    stopSelf()
                }.start()
            }
            ACTION_START -> {
                if (!License.allowed()) { state.value = ClientState.Idle; stopSelf(); return START_NOT_STICKY }   // trial over / Bazaar silent
                License.setInUse(true)
                val ip = intent.getStringExtra("ip") ?: return START_NOT_STICKY
                val code = intent.getStringExtra("code") ?: return START_NOT_STICKY
                val port = intent.getIntExtra("port", -1)
                val bt = intent.getBooleanExtra("bt", false)
                state.value = ClientState.Connecting
                wantRun = true
                startForegroundNotif(Strings.system().clientConnecting)
                worker?.interrupt()
                worker = Thread { runLoop(ip, code, port, bt) }.also { it.isDaemon = true; it.start() }
            }
        }
        return START_NOT_STICKY
    }

    /** Records why this attempt ended and releases everything; [runLoop] decides whether to try again. */
    private fun fail(kind: ConnError) {
        lastFail = kind
        AppLog.i("connection ended: $kind")
        teardown()
    }

    /** Temporary problems (Wi-Fi blip, host restarted) are retried with growing pauses; real errors (wrong code, no permission) stop. */
    private fun runLoop(ip: String, code: String, portArg: Int, bt: Boolean) {
        var attempt = 0
        while (wantRun) {
            lastFail = null; reachedConnected = false
            connect(ip, code, portArg, bt)
            if (!wantRun) return
            val k = lastFail ?: return
            if (reachedConnected) attempt = 0
            val retry = k == ConnError.WIFI_LOST || k == ConnError.HOST_STOPPED
            if (!retry || attempt >= 6) {
                state.value = ClientState.Error(k)
                stopForegroundCompat()
                stopSelf()
                return
            }
            attempt++
            AppLog.i("retry $attempt after $k")
            state.value = ClientState.Connecting
            updateNotif(Strings.system().clientReconnecting)
            teardown()
            try { Thread.sleep(minOf(30_000L, 2_000L shl (attempt - 1))) } catch (_: InterruptedException) { return }
        }
    }

    private fun channel() {
        if (Build.VERSION.SDK_INT >= 26)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel("client", if (Strings.system().fa) "دریافت" else "Receiving", NotificationManager.IMPORTANCE_LOW))
    }

    private fun notif(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 2, Intent(this, ClientTunnelService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, "client")
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(Strings.system().clientNotifTitle)
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, Strings.system().disconnectDevice, stop)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startForegroundNotif(text: String) {
        channel()
        runCatching { startForeground(11, notif(text)) }
    }

    private fun updateNotif(text: String) {
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(11, notif(text)) }
    }

    private fun stopForegroundCompat() {
        runCatching { if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true) }
    }

    private fun connect(ip: String, code: String, portArg: Int, bt: Boolean) {
        val port = if (portArg > 0) portArg else Pairing.portFor(code)
        val user = Pairing.userFor(Net.deviceName(this))
        // the keep-alive check carries the "live" marker: only then does the host list this phone as connected
        val liveUser = Pairing.userFor(Net.deviceName(this), live = true)
        // over Bluetooth the phone keeps whatever network it has; nothing is bound to Wi-Fi
        val network: Network? = if (bt) null else (Connector.network ?: Net.wifiNetwork(this))
        val cfgFile = File(cacheDir, "tproxy.yml")
        try {
            cfgFile.writeText(
                """
                tunnel:
                  mtu: 1500
                  ipv4: 198.18.0.1
                  ipv6: 'fd00::1'
                socks5:
                  port: $port
                  address: $ip
                  udp: '${if (bt) "tcp" else "udp"}'
                  username: '$user'
                  password: '$code'
                mapdns:
                  address: 198.18.0.2
                  port: 53
                  network: 100.64.0.0
                  netmask: 255.192.0.0
                  cache-size: 10000
                misc:
                  task-stack-size: 81920
                  connect-timeout: 5000
                  tcp-read-write-timeout: 300000
                  udp-read-write-timeout: 60000
                  log-file: stderr
                  log-level: warn
                """.trimIndent()
            )

            val b = Builder()
                .setSession("HotShare")
                .setMtu(1500)
                .addAddress("198.18.0.1", 32)
                .addAddress("fd00::1", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("198.18.0.2")
                .setConfigureIntent(
                    PendingIntent.getActivity(
                        this, 0, Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            // The tunnel's own sockets (to the host) must bypass the secure connection.
            runCatching { b.addDisallowedApplication(packageName) }
            if (network != null) b.setUnderlyingNetworks(arrayOf(network))

            val pfd = b.establish()
            if (pfd == null) { lastDetail = Why.VPN_PERMISSION; fail(ConnError.VPN_DENIED); return }
            synchronized(lock) { tun = pfd }

            network?.let { runCatching { getSystemService(android.net.ConnectivityManager::class.java).bindProcessToNetwork(it) } }

            val started = synchronized(lock) {
                try {
                    TProxyService.TProxyStartService(cfgFile.absolutePath, pfd.fd).also { nativeStarted = it }
                } catch (t: Throwable) { ir.mrpc.hotshare.core.AppLog.i("engine load failed: ${t.javaClass.simpleName}"); lastDetail = Why.ENGINE_LOAD; false }
            }
            if (!started) { if (lastDetail == null) lastDetail = Why.ENGINE_START; fail(ConnError.ENGINE); return }

            // The engine reads its config file on its OWN thread, some time after TProxyStartService returned. The old code
            // deleted the file right here, so the engine often found nothing, quit at once and the last step failed with
            // "connection not established". The file is removed only after the engine has proven it is running.
            var alive = false
            for (k in 0 until 8) {
                Thread.sleep(250)
                alive = try { TProxyService.TProxyIsRunning() } catch (_: Throwable) { false }
                if (!alive && k >= 2) break
            }
            runCatching { cfgFile.delete() }      // it holds the code: do not leave it on disk
            if (!alive) { lastDetail = Why.ENGINE_STOPPED; fail(ConnError.ENGINE); return }

            running = true
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hotshare:client")
                .apply { setReferenceCounted(false); acquire(30 * 60 * 1000L) }
            up.value = 0; down.value = 0
            reachedConnected = true
            state.value = ClientState.Connected(System.currentTimeMillis())
            updateNotif(Strings.system().clientConnected)

            var misses = 0
            var wifiMisses = 0
            var ticks = 0
            var lastTotal = 0L
            val cmgr = getSystemService(android.net.ConnectivityManager::class.java)
            while (running) {
                Thread.sleep(2000)
                if (!running) break
                if (++ticks % 300 == 0) wake?.acquire(30 * 60 * 1000L)      // renewed every ~10 min, never held for hours blindly
                val st = synchronized(lock) {
                    if (nativeStarted) try { TProxyService.TProxyGetStats() } catch (_: Throwable) { null } else null
                }
                if (st != null && st.size >= 4) { up.value = st[1]; down.value = st[3] }
                // the 300 MB trial counts what this phone receives too; License stops everything the moment it runs out
                val total = up.value + down.value
                License.addUsage((total - lastTotal).coerceAtLeast(0)); lastTotal = total
                if (!License.allowed()) { wantRun = false; running = false; teardown(); state.value = ClientState.Idle; stopForegroundCompat(); stopSelf(); return }

                // 1) is the link to the host still there? (Bluetooth link, or the phone still on the host's Wi-Fi)
                val bound = Connector.network
                val wifiUp = if (bt) BtLinkClient.alive
                    else if (bound != null) cmgr.getNetworkCapabilities(bound) != null
                    else (Net.wifiNetwork(this) != null || Net.hasTetherLink())
                if (bt && !wifiUp) { lastDetail = Why.BT_LOST; fail(ConnError.BT_LOST); return }
                if (!wifiUp) wifiMisses++ else wifiMisses = 0
                if (wifiMisses >= 2) { fail(ConnError.WIFI_LOST); return }

                // 2) is the host still sharing (and is the code unchanged)?
                when (Socks5Probe.test(ip, port, code, liveUser)) {
                    Socks5Probe.Result.OK -> misses = 0
                    Socks5Probe.Result.WRONG_CODE -> { fail(ConnError.WRONG_CODE); return }
                    Socks5Probe.Result.UNREACHABLE -> misses++
                }
                if (misses >= 3) { fail(if (wifiUp) ConnError.HOST_STOPPED else ConnError.WIFI_LOST); return }
            }
        } catch (_: InterruptedException) {
            // replaced by a newer start
        } catch (t: Throwable) {
            ir.mrpc.hotshare.core.AppLog.i("tunnel error: ${t.javaClass.simpleName}"); lastDetail = Why.UNEXPECTED
            fail(ConnError.ENGINE)
        } finally {
            runCatching { cfgFile.delete() }
        }
    }

    private fun teardown() {
        running = false
        synchronized(lock) {
            if (nativeStarted) {
                runCatching { TProxyService.TProxyStopService() }
                nativeStarted = false
            }
            runCatching { tun?.close() }
            tun = null
        }
        wake?.let { if (it.isHeld) it.release() }; wake = null
        runCatching { getSystemService(android.net.ConnectivityManager::class.java).bindProcessToNetwork(Connector.network) }
    }

    override fun onRevoke() {
        wantRun = false
        Thread {
            teardown()
            state.value = ClientState.Idle
            stopSelf()
        }.start()
    }

    override fun onDestroy() {
        wantRun = false
        teardown()
        if (state.value is ClientState.Connected || state.value is ClientState.Connecting) state.value = ClientState.Idle
        super.onDestroy()
    }
}
