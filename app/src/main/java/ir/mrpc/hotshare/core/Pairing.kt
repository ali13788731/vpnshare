package ir.mrpc.hotshare.core

import android.net.Uri
import java.security.SecureRandom

/** Everything a receiver needs to reach a host. [ip] is null when only the code is known. */
data class Offer(
    val ip: String?,
    val code: String,
    val ssid: String? = null,
    val psk: String? = null,
    val name: String? = null,
    /** The host's address on the Wi-Fi it is connected to: when both phones are on that Wi-Fi nothing else is needed. */
    val lan: String? = null,
    /** L2CAP channel of the host's Bluetooth data link (Android 10+); null = the host has no Bluetooth link. */
    val psm: Int? = null,
    /** Bluetooth address the host was found at (set by the app after a scan, never put in a QR / link). */
    val btAddr: String? = null
)

object Pairing {
    private val rnd = SecureRandom()

    /** Random 8-digit code. It is the SOCKS5 password and the listening port is derived from it. */
    fun newCode(): String = (1..8).joinToString("") { rnd.nextInt(10).toString() }

    fun portFor(code: String): Int = Wire.portFor(code)

    fun pretty(code: String) = code.chunked(4).joinToString("  ")

    fun toUri(o: Offer): String {
        val b = Uri.Builder().scheme("hotshare").authority("connect")
        o.ip?.let { b.appendQueryParameter("ip", it) }
        b.appendQueryParameter("code", o.code)
        o.ssid?.takeIf { it.isNotEmpty() }?.let { b.appendQueryParameter("ssid", it) }
        o.psk?.takeIf { it.isNotEmpty() }?.let { b.appendQueryParameter("psk", it) }
        o.name?.takeIf { it.isNotEmpty() }?.let { b.appendQueryParameter("n", it) }
        o.lan?.takeIf { it.isNotEmpty() }?.let { b.appendQueryParameter("lan", it) }
        o.psm?.let { b.appendQueryParameter("psm", it.toString()) }
        return b.build().toString()
    }

    fun parse(text: String): Offer? {
        val u = runCatching { Uri.parse(text.trim()) }.getOrNull() ?: return null
        if (!"hotshare".equals(u.scheme, ignoreCase = true)) return null
        // only the code is normalised (Persian/Arabic digits); names and passwords must stay exactly as typed
        val code = normalizeDigits(u.getQueryParameter("code")?.trim() ?: return null)
        if (!code.matches(Regex("\\d{8}"))) return null
        val ip = u.getQueryParameter("ip")
        if (ip != null && !ip.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))) return null
        val lan = u.getQueryParameter("lan")
        if (lan != null && !lan.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))) return null
        val psm = u.getQueryParameter("psm")?.toIntOrNull()?.takeIf { it in 1..65535 }
        return Offer(ip, code, u.getQueryParameter("ssid"), u.getQueryParameter("psk"), u.getQueryParameter("n"), lan, psm)
    }

    /** SOCKS5 username that carries this phone's name (and stable id) so the host can show and remember who is connected. */
    fun userFor(name: String, deviceId: String? = Prefs.deviceId.takeIf { it.isNotEmpty() }, live: Boolean = false): String = Wire.userFor(name, deviceId, live)

    fun nameFromUser(u: String): String? = Wire.parseUser(u).name

    /** Persian/Arabic digits to ASCII. */
    fun normalizeDigits(s: String) = s.map {
        when (it) {
            in '۰'..'۹' -> '0' + (it - '۰')
            in '٠'..'٩' -> '0' + (it - '٠')
            else -> it
        }
    }.joinToString("")
}
