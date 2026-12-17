package ir.mrpc.hotshare.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.mrpc.hotshare.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Why the app is (not) usable right now. The UI shows a full-screen gate for everything except [OK]. */
enum class Gate {
    /** First start: waiting for the first answer from Bazaar. */
    CHECKING,
    /** Never verified yet (or verification too old) and Bazaar can't be reached because there is no internet. */
    NO_INTERNET,
    /** Bazaar is not installed / too old / not signed in. */
    NO_BAZAAR,
    /** Bazaar did not answer (timeout / error). */
    BAZAAR_ERROR,
    /** The 300 MB trial is used up and there is no active subscription. */
    TRIAL_OVER,
    OK
}

/**
 * Access control. Rules:
 *  - The very first time, the app does not open at all until Bazaar has answered (needs internet + Bazaar).
 *  - After that Bazaar is asked again every [POLL_ACTIVE_MS] while the app is in use. If it cannot be reached for longer than the
 *    grace time (short for trial users, longer for subscribers) the app locks until it can.
 *  - Trial = 300 MB of traffic this phone shared or received. Usage is stored in several places (see [TrialStore]), so
 *    reinstalling or clearing data does not give a new trial.
 *  - When the trial is over and Bazaar reports no active subscription, sharing and receiving are stopped and the app stays locked.
 *  - Paid = Bazaar lists one of our subscription SKUs for the signed-in account (it drops it itself when it lapses).
 */
object License {
    const val TRIAL_BYTES = 300L * 1024 * 1024
    const val SKU_MONTHLY = "sub_monthly"
    const val SKU_YEARLY = "sub_yearly"
    private const val POLL_ACTIVE_MS = 15_000L
    private const val POLL_IDLE_MS = 45_000L
    private const val GRACE_TRIAL_MS = 2 * 60_000L          // trial user: at most 2 min without Bazaar's answer
    private const val GRACE_PAID_MS = 6 * 60 * 60_000L      // subscriber: 6 h (tunnels, flights ...)
    private const val QUERY_TIMEOUT_MS = 12_000L

    var gate by mutableStateOf(Gate.CHECKING); private set
    var subscribed by mutableStateOf(false); private set
    var used by mutableStateOf(0L); private set
    /** Wall-clock time of the last successful Bazaar answer (0 = never in this run). */
    @Volatile var lastOkAt = 0L; private set
    var lastCheckMs by mutableStateOf(0L); private set

    @Volatile private var verifiedEver = false
    @Volatile private var inUse = false
    private lateinit var app: Context
    private var scope: CoroutineScope? = null
    private val lock = Mutex()
    private var lastSaved = 0L
    private var lastSavedUsed = 0L

    /** Called when the gate closes: the app stops sharing / receiving. Set once from the Application. */
    var onBlocked: (() -> Unit)? = null

    fun init(ctx: Context) {
        if (scope != null) return
        app = ctx.applicationContext
        TrialStore.init(app)
        val sp = app.getSharedPreferences("hotshare", Context.MODE_PRIVATE)
        val r = TrialStore.load(sp.getLong("usedBytes", 0), sp.getBoolean("verified", false))
        used = r.used; verifiedEver = r.verified
        persist(force = true)
        recompute()
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default); scope = sc
        sc.launch {
            while (isActive) {
                check()
                delay(if (inUse || gate != Gate.OK) POLL_ACTIVE_MS else POLL_IDLE_MS)
            }
        }
    }

    /** Sharing or receiving is on: poll faster. */
    fun setInUse(v: Boolean) { inUse = v }

    val remainingBytes get() = (TRIAL_BYTES - used).coerceAtLeast(0)
    /** May sharing / receiving run right now? */
    fun allowed() = gate == Gate.OK

    /** Adds shared / received traffic to the trial counter (no-op for subscribers). */
    fun addUsage(delta: Long) {
        if (delta <= 0 || subscribed) return
        used += delta
        if (used >= TRIAL_BYTES) { persist(force = true); recompute() } else persist(force = false)
    }

    private fun persist(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSaved < 1_000 && used - lastSavedUsed < 256 * 1024) return
        lastSavedUsed = used
        lastSaved = now
        val sp = app.getSharedPreferences("hotshare", Context.MODE_PRIVATE)
        sp.edit().putLong("usedBytes", used).putBoolean("verified", verifiedEver).apply()
        TrialStore.save(TrialStore.Rec(used, verifiedEver), force)
    }

    private fun online(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private sealed class Answer {
        data class Ok(val subscribed: Boolean) : Answer()
        data object NoBazaar : Answer()
        data object Failed : Answer()
    }

    private var failure: Gate = Gate.BAZAAR_ERROR

    private fun cfg() = PaymentConfiguration(
        if (BuildConfig.BAZAAR_RSA.isNotEmpty()) SecurityCheck.Enable(BuildConfig.BAZAAR_RSA) else SecurityCheck.Disable
    )

    /** One round trip to Bazaar: connect, list active subscriptions, disconnect. Never hangs longer than the timeout. */
    private suspend fun ask(): Answer = withTimeoutOrNull(QUERY_TIMEOUT_MS) {
        suspendCancellableCoroutine<Answer> { cont ->
            val done = java.util.concurrent.atomic.AtomicBoolean(false)
            fun finish(a: Answer, c: ir.cafebazaar.poolakey.Connection?) {
                if (done.compareAndSet(false, true)) { runCatching { c?.disconnect() }; if (cont.isActive) cont.resume(a) {} }
            }
            val payment = Payment(app, cfg())
            var conn: ir.cafebazaar.poolakey.Connection? = null
            conn = payment.connect {
                connectionFailed {
                    val n = it.javaClass.simpleName
                    finish(if (n.contains("BazaarNotFound") || n.contains("NotInstalled")) Answer.NoBazaar else Answer.Failed, conn)
                }
                disconnected { finish(Answer.Failed, conn) }
                connectionSucceed {
                    payment.getSubscribedProducts {
                        querySucceed { list -> finish(Answer.Ok(list.any { p -> p.productId == SKU_MONTHLY || p.productId == SKU_YEARLY }), conn) }
                        queryFailed { finish(Answer.Failed, conn) }
                    }
                }
            }
            cont.invokeOnCancellation { runCatching { conn?.disconnect() } }
        }
    } ?: Answer.Failed

    /** Asks Bazaar now (also called by the "try again" button). Safe to call from anywhere. */
    suspend fun check() = lock.withLock {
        lastCheckMs = System.currentTimeMillis()
        if (!online()) { failure = Gate.NO_INTERNET; recompute(); return@withLock }
        when (val a = ask()) {
            is Answer.Ok -> {
                lastOkAt = System.currentTimeMillis()
                if (!verifiedEver) { verifiedEver = true; persist(force = true) }
                if (subscribed != a.subscribed) subscribed = a.subscribed
            }
            Answer.NoBazaar -> failure = Gate.NO_BAZAAR
            Answer.Failed -> failure = if (online()) Gate.BAZAAR_ERROR else Gate.NO_INTERNET
        }
        recompute()
    }

    fun checkAsync() { scope?.launch { check() } }

    private fun recompute() {
        val now = System.currentTimeMillis()
        val fresh = lastOkAt != 0L && now - lastOkAt < (if (subscribed) GRACE_PAID_MS else GRACE_TRIAL_MS)
        val g = when {
            !fresh && lastCheckMs == 0L -> Gate.CHECKING            // nothing asked yet in this run
            !fresh -> failure                                         // Bazaar has not answered (first run, or silent for too long)
            !subscribed && used >= TRIAL_BYTES -> Gate.TRIAL_OVER
            else -> Gate.OK
        }
        if (g != gate) {
            val wasOk = gate == Gate.OK
            gate = g
            if (wasOk) onBlocked?.invoke()
        }
    }

    /** Light periodic re-evaluation (grace timers expire without any new answer). */
    fun tick() = recompute()
}
