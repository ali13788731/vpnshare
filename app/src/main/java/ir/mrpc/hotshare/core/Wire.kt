package ir.mrpc.hotshare.core

import java.security.MessageDigest

/**
 * Pure-JVM helpers of the wire contract (no Android classes) so they can be unit-tested on a desktop JVM
 * and shared one-to-one with the Windows client.
 *
 * SOCKS5 username format:  hs:<base64url(name)>[:<deviceId>]
 * The device id is optional so older receivers (without an id) keep working; they are then identified by IP.
 */
object Wire {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun b64Encode(data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else -1
            sb.append(ALPHABET[b0 shr 2])
            sb.append(ALPHABET[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) sb.append(ALPHABET[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
            if (b2 >= 0) sb.append(ALPHABET[b2 and 63])
            i += 3
        }
        return sb.toString()
    }

    fun b64Decode(s: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var acc = 0
        var bits = 0
        for (ch in s) {
            val v = ALPHABET.indexOf(ch)
            if (v < 0) return null
            acc = (acc shl 6) or v
            bits += 6
            if (bits >= 8) { bits -= 8; out.write((acc shr bits) and 0xff) }
        }
        return out.toByteArray()
    }

    /** Like take(n) but never cuts an emoji (surrogate pair) in half. */
    fun safeTake(s: String, n: Int): String {
        var e = minOf(n, s.length)
        if (e in 1 until s.length && Character.isHighSurrogate(s[e - 1])) e--
        return s.substring(0, e)
    }

    private val idRe = Regex("^[A-Za-z0-9]{6,32}$")

    /**
     * [live] = this connection is the receiver's keep-alive check while its tunnel is up. Only then (and only for an
     * already approved device) does the host list the phone as "connected"; the quick checks made *before* the tunnel
     * exists must not make a phone look connected.
     */
    fun userFor(name: String, deviceId: String? = null, live: Boolean = false): String {
        val n = safeTake(name.trim(), 24).ifEmpty { "Device" }
        val base = "hs:" + b64Encode(n.toByteArray(Charsets.UTF_8))
        return if (deviceId != null && idRe.matches(deviceId)) (if (live) "$base:$deviceId:L" else "$base:$deviceId") else base
    }

    class Who(val name: String?, val id: String?, val live: Boolean = false)

    fun parseUser(u: String): Who {
        if (!u.startsWith("hs:")) return Who(null, null)
        val parts = u.substring(3).split(':')
        val name = b64Decode(parts[0])?.toString(Charsets.UTF_8)?.trim()?.takeIf { it.isNotEmpty() }
        val id = parts.getOrNull(1)?.takeIf { idRe.matches(it) }
        return Who(name, id, id != null && parts.getOrNull(2) == "L")
    }

    /**
     * Listening port derived from the code, so a receiver that only knows the code can find the port.
     * NOTE: this reveals the first 4 digits of the code to anyone who scans ports; the remaining digits plus the
     * lock-out and the per-device approval are what protect the session (see Socks5Server).
     */
    fun portFor(code: String): Int = 20000 + (code.take(4).toIntOrNull() ?: 0) % 20000

    fun constantTimeEquals(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)
}
