package ir.mrpc.hotshare.host

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/**
 * Answers "who is sharing here?" broadcasts from the Windows app (and any receiver that speaks the same tiny protocol):
 *   query  : "HS1?"
 *   answer : "HS1!<port>|<device name>|<status>|<device id>"
 * It carries NO secret: the answer only tells where to knock; the 8-digit code is still needed to get in.
 * Works on the hotspot, on any shared Wi-Fi/LAN and over a USB-tethering link - no /24 scanning needed.
 */
class DiscoveryResponder(
    private val port: () -> Int, private val name: () -> String, private val status: () -> String = { "" },
    private val listen: Int = PORT, private val id: () -> String = { "" }
) {
    companion object { const val PORT = 47474 }

    @Volatile private var sock: DatagramSocket? = null

    fun start(): Boolean = try {
        val s = DatagramSocket(null)
        s.reuseAddress = true
        s.bind(InetSocketAddress(listen))
        sock = s
        Thread {
            val buf = ByteArray(64)
            var windowStart = 0L
            var inWindow = 0
            while (!s.isClosed) {
                try {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val now = System.currentTimeMillis()
                    if (now - windowStart > 1000) { windowStart = now; inWindow = 0 }
                    if (++inWindow > 20) continue                      // never become a traffic amplifier
                    if (p.length >= 4 && String(buf, 0, 4, Charsets.US_ASCII) == "HS1?") {
                        // HS1!<port>|<name>|<status>|<device id>  (the id is new; older receivers simply ignore the 4th field)
                        val out = "HS1!${port()}|${name().take(24).replace('|', ' ')}|${status()}|${id()}".toByteArray(Charsets.UTF_8)
                        s.send(DatagramPacket(out, out.size, p.socketAddress))
                    }
                } catch (_: Exception) { if (s.isClosed) break }
            }
        }.also { it.isDaemon = true; it.name = "hs-discovery" }.start()
        true
    } catch (_: Exception) { false }

    fun stop() { runCatching { sock?.close() }; sock = null }
}
