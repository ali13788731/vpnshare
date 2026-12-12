package ir.mrpc.hotshare.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/**
 * The network half of the radar: broadcasts "HS1?" and collects who is sharing (computers and phones).
 * This is how a computer shows up on a phone, because the Windows app does not advertise over Bluetooth.
 */
object LanScanner {
    data class Peer(val ip: String, val name: String)

    /** Blocking (about [waitMs]); call from a background dispatcher. */
    fun scan(waitMs: Int = 1200): List<Peer> {
        val found = LinkedHashMap<String, Peer>()
        runCatching {
            val nets = NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.name.startsWith("tun") && !it.name.startsWith("rmnet") && !it.name.startsWith("ccmni") }
            val mine = nets.flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().map { it.hostAddress }.toSet()
            val targets = nets.flatMap { it.interfaceAddresses }.mapNotNull { it.broadcast } + InetAddress.getByName("255.255.255.255")
            DatagramSocket().use { s ->
                s.broadcast = true
                s.soTimeout = 250
                val q = "HS1?".toByteArray()
                targets.distinct().forEach { runCatching { s.send(DatagramPacket(q, q.size, it, DISCOVERY_PORT)) } }
                val end = System.currentTimeMillis() + waitMs
                val buf = ByteArray(256)
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
                    val text = String(buf, 0, p.length, Charsets.UTF_8)
                    val ip = p.address.hostAddress ?: continue
                    if (!text.startsWith("HS1!") || ip in mine) continue
                    found[ip] = Peer(ip, text.substringAfter('|', ip).take(24))
                }
            }
        }
        return found.values.toList()
    }

    private const val DISCOVERY_PORT = 47474
}
