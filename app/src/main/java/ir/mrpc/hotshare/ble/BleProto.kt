package ir.mrpc.hotshare.ble

import java.util.UUID

object BleProto {
    val SERVICE: UUID = UUID.fromString("5f1c0001-8a3e-4d2b-9c7a-6d6f74736872")
    val CHAR_REQ: UUID = UUID.fromString("5f1c0002-8a3e-4d2b-9c7a-6d6f74736872")   // client writes its name
    val CHAR_RES: UUID = UUID.fromString("5f1c0003-8a3e-4d2b-9c7a-6d6f74736872")   // client reads status / offer
    const val COMPANY_ID = 0x0FF0

    const val ST_WAIT = 0
    const val ST_OK = 1
    const val ST_DENIED = 2

    /** Client hello: "<12 hex id>|<name>" */
    fun hello(id: String, name: String): ByteArray = "$id|".toByteArray(Charsets.UTF_8) + clip(name, 40)

    fun parseHello(raw: String): Pair<String?, String> {
        val i = raw.indexOf('|')
        if (i == 12 && raw.substring(0, 12).all { it in '0'..'9' || it in 'a'..'f' })
            return raw.substring(0, 12) to raw.substring(13).trim().ifEmpty { "Device" }
        return null to raw.ifEmpty { "Device" }
    }

    /**
     * What the host puts in its Bluetooth advertisement: "#<4 hex of the device id><name>". The id lets a scanner
     * recognise the same phone even when Android changes its Bluetooth address, and lets the radar match it with the
     * same phone seen on the network (one entry instead of two).
     */
    fun advPayload(id: String, name: String): ByteArray {
        val tag = id.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }.take(4).padEnd(4, '0')
        return "#$tag".toByteArray(Charsets.US_ASCII) + clip(name, 21)
    }

    /** (short id or null, name) from an advertisement made by [advPayload]; older versions sent the bare name. */
    fun parseAdv(raw: String): Pair<String?, String> {
        if (raw.length >= 5 && raw[0] == '#' && raw.substring(1, 5).all { it in '0'..'9' || it in 'a'..'f' })
            return raw.substring(1, 5) to raw.substring(5).trim()
        return null to raw.trim()
    }

    /** Same phone? ids win; otherwise names (one may be cut shorter than the other). */
    fun sameName(a: String, b: String): Boolean {
        val x = a.trim(); val y = b.trim()
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || x.startsWith(y) || y.startsWith(x)
    }

    /** UTF-8 prefix of at most [maxBytes] bytes, cut on a character boundary. */
    fun clip(s: String, maxBytes: Int): ByteArray {
        val sb = StringBuilder()
        var size = 0
        for (ch in s.trim()) {
            val n = ch.toString().toByteArray(Charsets.UTF_8).size
            if (size + n > maxBytes) break
            sb.append(ch); size += n
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}

data class NearbyDevice(
    val address: String,
    val name: String,
    val rssi: Float,
    val lastSeen: Long,
    /** First 4 hex of the host's device id (null for hosts running an older version). */
    val shortId: String? = null
)

sealed class BleResult {
    data class Offer(val uri: String) : BleResult()
    data object Denied : BleResult()
    data object Failed : BleResult()
}
