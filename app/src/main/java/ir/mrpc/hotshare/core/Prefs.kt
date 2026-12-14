package ir.mrpc.hotshare.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.mrpc.hotshare.host.DeviceRule

object Prefs {
    private lateinit var sp: SharedPreferences

    var theme by mutableStateOf("system")          // system | light | dark
    var lang by mutableStateOf("fa")               // fa | en  (Persian is the default)
    var autoStart by mutableStateOf(true)
    var keepScreenOn by mutableStateOf(true)
    var autoHotspot by mutableStateOf(true)
    var autoApprove by mutableStateOf(false)
    var apSsid by mutableStateOf("")               // saved system-hotspot name (optional)
    var apPsk by mutableStateOf("")                // saved system-hotspot password (optional)
    var code by mutableStateOf("")
    var askedNotif = false
    /** Stable random id of THIS phone; sent to hosts so they can remember "always allow". */
    var deviceId = ""

    /** Trial traffic used (shared + received). Lives in [License] / [TrialStore] (several tamper-resistant copies). */
    val usedBytes: Long get() = License.used
    var trustedCount by mutableStateOf(0)
    private val trusted = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** The one combined tutorial: shown automatically on the very first launch only. */
    var tutorialSeen = false
    /** When on (Menu -> General), the tutorial is shown every time the app opens. */
    var tutorialAtStart by mutableStateOf(false)
    /** What the Receive screen shows: "phone" (radar) or "computer". */
    var peerMode by mutableStateOf("phone")
    /** Optional manual address of the computer (when automatic discovery can't find it). */
    var computerIp by mutableStateOf("")
    /** Last successful connection (hotshare:// link + name) for one-tap reconnect. */
    var lastUri by mutableStateOf("")
    var lastName by mutableStateOf("")
    /** Host: let receivers reach private networks (10.x, 192.168.x) behind the host's secure connection. Off = safer. */
    var allowPrivate by mutableStateOf(false)
    /** Host: "all" = share what the phone uses (internet + secure connection), "vpn" = share only while the secure connection is on. */
    var method by mutableStateOf("")
    var rxMethod by mutableStateOf("")
    var shareScope by mutableStateOf("all")
    /** Host: ask "what to share?" every time sharing starts. */
    var askScope by mutableStateOf(true)
    /** Host: maximum number of devices at once. */
    var maxDevices by mutableStateOf(8)
    /** Host: speed cap for all devices together in KB/s (0 = none). */
    var globalLimitKb by mutableStateOf(0)
    /** Low-power mode: slower status refresh, no animations that are not needed. */
    var lowPower by mutableStateOf(false)
    /** After "Stop sharing": switch Bluetooth off and offer to switch off hotspot / Wi-Fi. */
    var turnOffOnStop by mutableStateOf(true)
    /** Don't post the "approaching data limit" notifications. */
    var quietWarnings by mutableStateOf(false)
    private val rules = java.util.concurrent.ConcurrentHashMap<String, DeviceRule>()
    fun deviceRules(): Map<String, DeviceRule> = rules
    fun saveRule(id: String, r: DeviceRule) {
        if (r == DeviceRule()) rules.remove(id) else rules[id] = r
        sp.edit().putStringSet("rules", rules.map { "${it.key}|${it.value.limitBps}|${it.value.quota}|${if (it.value.highPriority) 1 else 0}|${if (it.value.blocked) 1 else 0}" }.toSet()).apply()
    }

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("hotshare", Context.MODE_PRIVATE)
        theme = sp.getString("theme", "system") ?: "system"
        lang = sp.getString("lang", "fa") ?: "fa"
        autoStart = sp.getBoolean("autoStart", true)
        keepScreenOn = sp.getBoolean("keepOn", true)
        autoHotspot = sp.getBoolean("autoHotspot", true)
        autoApprove = sp.getBoolean("autoApprove", false)
        apSsid = sp.getString("apSsid", "") ?: ""
        apPsk = Secret.dec(sp.getString("apPsk", "") ?: "")
        askedNotif = sp.getBoolean("askedNotif", false)
        // an update of an install that already saw the old per-screen tour must not replay the tutorial
        tutorialSeen = sp.getBoolean("tutSeen", false) || sp.contains("tour_home")
        tutorialAtStart = sp.getBoolean("tutAtStart", false)
        peerMode = sp.getString("peerMode", "phone") ?: "phone"
        computerIp = sp.getString("computerIp", "") ?: ""
        lastUri = Secret.dec(sp.getString("lastUri", "") ?: "")
        allowPrivate = sp.getBoolean("allowPrivate", false)
        shareScope = (sp.getString("shareScope", "all") ?: "all").takeIf { it == "all" || it == "vpn" } ?: "all"
        method = sp.getString("method", "") ?: ""
        rxMethod = sp.getString("rxMethod", "") ?: ""
        askScope = sp.getBoolean("askScope", true)
        maxDevices = sp.getInt("maxDevices", 8).coerceIn(1, 32)
        globalLimitKb = sp.getInt("globalLimitKb", 0).coerceAtLeast(0)
        lowPower = sp.getBoolean("lowPower", false)
        quietWarnings = sp.getBoolean("quietWarnings", false)
        turnOffOnStop = sp.getBoolean("turnOffOnStop", true)
        sp.getStringSet("rules", emptySet())?.forEach { e ->
            val p = e.split('|')
            if (p.size == 5) rules[p[0]] = DeviceRule(p[1].toLongOrNull() ?: 0, p[2].toLongOrNull() ?: 0, p[3] == "1", p[4] == "1")
        }
        lastName = sp.getString("lastName", "") ?: ""
        code = Secret.dec(sp.getString("code", null) ?: "").takeIf { it.matches(Regex("\\d{8}")) }
            ?: Pairing.newCode().also { sp.edit().putString("code", Secret.enc(it)).apply() }
        deviceId = sp.getString("deviceId", null)
            ?: java.util.UUID.randomUUID().toString().replace("-", "").take(12).also { sp.edit().putString("deviceId", it).apply() }
        sp.getStringSet("trusted", emptySet())?.forEach { e ->
            val i = e.indexOf('|')
            if (i > 0) trusted[e.substring(0, i)] = e.substring(i + 1)
        }
        trustedCount = trusted.size
    }

    fun isTrusted(id: String) = trusted.containsKey(id)
    fun trust(id: String, name: String) { trusted[id] = name; persistTrusted() }
    fun clearTrusted() { trusted.clear(); persistTrusted() }
    private fun persistTrusted() {
        sp.edit().putStringSet("trusted", trusted.map { "${it.key}|${it.value}" }.toSet()).apply()
        trustedCount = trusted.size
    }

    fun save() {
        sp.edit()
            .putString("theme", theme)
            .putString("lang", lang)
            .putBoolean("autoStart", autoStart)
            .putBoolean("keepOn", keepScreenOn)
            .putBoolean("autoHotspot", autoHotspot)
            .putBoolean("autoApprove", autoApprove)
            .putString("apSsid", apSsid)
            .putString("apPsk", Secret.enc(apPsk))
            .putBoolean("allowPrivate", allowPrivate)
            .putString("shareScope", shareScope)
            .putBoolean("askScope", askScope)
            .putString("method", method).putString("rxMethod", rxMethod)
            .putInt("maxDevices", maxDevices)
            .putInt("globalLimitKb", globalLimitKb)
            .putBoolean("lowPower", lowPower)
            .putBoolean("quietWarnings", quietWarnings)
            .putBoolean("turnOffOnStop", turnOffOnStop)
            .putBoolean("askedNotif", askedNotif)
            .putBoolean("tutSeen", tutorialSeen)
            .putBoolean("tutAtStart", tutorialAtStart)
            .putString("peerMode", peerMode)
            .putString("computerIp", computerIp)
            .putString("lastUri", Secret.enc(lastUri))
            .putString("lastName", lastName)
            .putString("code", Secret.enc(code))
            .apply()
    }

    /** Should the tutorial open right after the splash screen? */
    fun showTutorialOnStart(): Boolean = !tutorialSeen || tutorialAtStart

    fun rememberLast(uri: String, name: String?) { lastUri = uri; lastName = name.orEmpty(); save() }

    fun markTutorialSeen() { tutorialSeen = true; save() }

    fun newCode() {
        code = Pairing.newCode()
        save()
    }
}
