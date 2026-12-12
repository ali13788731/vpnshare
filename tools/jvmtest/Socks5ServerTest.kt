import ir.mrpc.hotshare.core.Wire
import ir.mrpc.hotshare.host.*
import java.io.*
import java.net.*
import kotlin.concurrent.thread

var failures = 0
fun check(name: String, ok: Boolean) { println((if (ok) "PASS " else "FAIL ") + name); if (!ok) failures++ }

class S5(val port: Int, val user: String, val pass: String) {
    val s = Socket("127.0.0.1", port); val i = DataInputStream(s.getInputStream()); val o = s.getOutputStream()
    init { s.soTimeout = 15000 }
    fun auth(): Int {
        o.write(byteArrayOf(5, 1, 2)); i.readUnsignedByte(); i.readUnsignedByte()
        val u = user.toByteArray(); val p = pass.toByteArray()
        o.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
        i.readUnsignedByte(); return i.readUnsignedByte()
    }
    fun connect(host: String, port: Int): Int {
        val h = InetAddress.getByName(host).address
        o.write(byteArrayOf(5, 1, 0, 1) + h + byteArrayOf((port shr 8).toByte(), port.toByte()))
        i.readFully(ByteArray(1)); val rep = i.readUnsignedByte(); i.readFully(ByteArray(8)); return rep
    }
}

fun main() {
    val echo = ServerSocket(0); val ep = echo.localPort
    thread(isDaemon = true) { while (true) { val c = echo.accept(); thread(isDaemon = true) { runCatching { c.getInputStream().copyTo(c.getOutputStream()) } } } }
    val code = "12345678"
    check("wire user roundtrip", Wire.parseUser(Wire.userFor("Ali 📱", "abc123def456")).let { it.name == "Ali 📱" && it.id == "abc123def456" })
    check("wire old user (no id)", Wire.parseUser(Wire.userFor("Bob")).let { it.name == "Bob" && it.id == null })

    // 1) basic proxy + accounting
    val port = 31001
    val srv = Socks5Server(code, port, ServerConfig(blockLocal = false, allowPrivate = true)); srv.start(); Thread.sleep(200)
    val a = S5(port, Wire.userFor("PhoneA", "devA00000001"), code)
    check("auth ok", a.auth() == 0)
    check("connect echo", a.connect("127.0.0.1", ep) == 0)
    a.o.write("hello".toByteArray()); val b = ByteArray(5); a.i.readFully(b)
    check("echo data", String(b) == "hello")
    Thread.sleep(600)
    val ci = srv.clients().firstOrNull()
    check("device listed w/ name+id+bytes", ci != null && ci.name == "PhoneA" && ci.id == "devA00000001" && ci.up >= 5 && ci.down >= 5)

    // 2) wrong code -> fail, lockout after 5
    var rejected = 0
    repeat(5) { val w = S5(port, "hs:x", "00000000"); if (runCatching { w.auth() }.getOrDefault(9) == 1) rejected++ }
    check("wrong code rejected x5", rejected == 5)
    val w6 = S5(port, "hs:x", code); val r6 = runCatching { w6.auth() }.getOrDefault(-1)
    check("IP locked after 5 failures (even right code)", r6 != 0)
    srv.stop()

    // 3) kick / block / rule
    val srv2 = Socks5Server(code, 31002, ServerConfig(blockLocal = false, allowPrivate = true)); srv2.start(); Thread.sleep(200)
    val k = S5(31002, Wire.userFor("K", "kkkkkk000001"), code); k.auth(); k.connect("127.0.0.1", ep)
    srv2.kick("kkkkkk000001"); Thread.sleep(300)
    check("kick closes sockets", runCatching { k.o.write(1); k.o.flush(); k.i.read() == -1 }.getOrDefault(true))
    srv2.block("kkkkkk000001")
    val k2 = S5(31002, Wire.userFor("K", "kkkkkk000001"), code)
    check("blocked device refused", runCatching { k2.auth() != 0 }.getOrDefault(true))
    srv2.unblock("kkkkkk000001")
    val k3 = S5(31002, Wire.userFor("K", "kkkkkk000001"), code)
    check("unblocked device ok", k3.auth() == 0 && k3.connect("127.0.0.1", ep) == 0)

    // 4) speed limit (20 KB/s upload+download shared per-dir) 60KB should take >= ~2s
    srv2.setRule("kkkkkk000001", DeviceRule(limitBps = 20_000))
    val t0 = System.currentTimeMillis()
    val sink = thread { val buf = ByteArray(60_000); k3.i.readFully(buf) }
    k3.o.write(ByteArray(60_000)); k3.o.flush(); sink.join(30000)
    val dt = System.currentTimeMillis() - t0
    check("speed limit enforced (took ${dt}ms, want >=2000)", dt >= 2000)

    // 5) quota
    srv2.setRule("kkkkkk000001", DeviceRule(quota = 1000))
    val q = S5(31002, Wire.userFor("K", "kkkkkk000001"), code); q.auth()
    check("over-quota connect denied", runCatching { q.connect("127.0.0.1", ep) == 2 }.getOrDefault(true))
    srv2.stop()

    // 6) destination policy
    val srv3 = Socks5Server(code, 31003, ServerConfig()); srv3.start(); Thread.sleep(200)
    val p1 = S5(31003, Wire.userFor("P", "pppppp000001"), code); p1.auth()
    check("loopback destination refused (rep 2)", p1.connect("127.0.0.1", ep) == 2)
    check("policy: private refused", !srv3.allowedDestination(InetAddress.getByName("192.168.1.5")) && !srv3.allowedDestination(InetAddress.getByName("10.1.2.3")) && !srv3.allowedDestination(InetAddress.getByName("100.64.0.1")))
    check("policy: public allowed", srv3.allowedDestination(InetAddress.getByName("8.8.8.8")))
    srv3.stop()

    // 7) approval: deny then allow
    var asked = 0
    val srv4 = Socks5Server(code, 31004, ServerConfig(blockLocal = false, allowPrivate = true), approve = { id, _, _ -> asked++; id.endsWith("yes") })
    srv4.start(); Thread.sleep(200)
    val d1 = S5(31004, Wire.userFor("D", "devNoNo00001"), code); d1.auth()
    check("unapproved device denied", d1.connect("127.0.0.1", ep) == 2)
    val d2 = S5(31004, Wire.userFor("D", "devAllowyes"), code); d2.auth()
    check("approved device allowed", d2.connect("127.0.0.1", ep) == 0)
    val d3 = S5(31004, Wire.userFor("D", "devAllowyes"), code); d3.auth(); d3.connect("127.0.0.1", ep)
    check("approval asked once per device (asked=$asked)", asked == 2)
    srv4.stop()

    // 8) UDP associate
    val srv5 = Socks5Server(code, 31005, ServerConfig(blockLocal = false, allowPrivate = true)); srv5.start(); Thread.sleep(200)
    val ue = DatagramSocket(0, InetAddress.getByName("127.0.0.1")); thread(isDaemon = true) { val b = ByteArray(100); while (true) { val p = DatagramPacket(b, b.size); ue.receive(p); ue.send(DatagramPacket(b, p.length, p.address, p.port)) } }
    val u = S5(31005, Wire.userFor("U", "uuuuuu000001"), code); u.auth()
    u.o.write(byteArrayOf(5, 3, 0, 1, 0, 0, 0, 0, 0, 0)); u.i.readFully(ByteArray(1)); val rep = u.i.readUnsignedByte(); u.i.readFully(ByteArray(6)); val rp = u.i.readUnsignedShort()
    val ds = DatagramSocket(); ds.soTimeout = 3000
    val payload = "ping".toByteArray()
    val pkt = byteArrayOf(0, 0, 0, 1, 127, 0, 0, 1, (ue.localPort shr 8).toByte(), ue.localPort.toByte()) + payload
    ds.send(DatagramPacket(pkt, pkt.size, InetAddress.getByName("127.0.0.1"), rp))
    val rb = ByteArray(200); val rpk = DatagramPacket(rb, rb.size)
    val got = runCatching { ds.receive(rpk); String(rb, 10, rpk.length - 10) }.getOrNull()
    check("udp associate echo (rep=$rep)", rep == 0 && got == "ping")
    srv5.stop()

    // 9) connection cap
    val srv6 = Socks5Server(code, 31006, ServerConfig(blockLocal = false, allowPrivate = true, maxPerDevice = 3)); srv6.start(); Thread.sleep(200)
    val reps = (1..5).map { val c = S5(31006, Wire.userFor("C", "cccccc000001"), code); c.auth(); c.connect("127.0.0.1", ep) }
    check("per-device connection cap ($reps)", reps.count { it == 0 } == 3 && reps.count { it == 1 } == 2)
    srv6.stop()

    // 10) device cap
    val srv7 = Socks5Server(code, 31007, ServerConfig(blockLocal = false, allowPrivate = true, maxDevices = 2)); srv7.start(); Thread.sleep(200)
    val dv = (1..3).map { n -> val c = S5(31007, Wire.userFor("M$n", "mmmmmm00000$n"), code); val a0 = runCatching { c.auth() }.getOrDefault(9); if (a0 == 0) c.connect("127.0.0.1", ep); a0 }
    check("max devices cap ($dv)", dv == listOf(0, 0, 1))
    srv7.stop()

    // 11) discovery responder
    val dr = DiscoveryResponder({ 24680 }, { "My Phone" }, 47999); check("discovery start", dr.start())
    val dq = DatagramSocket(); dq.soTimeout = 2000; dq.broadcast = true
    dq.send(DatagramPacket("HS1?".toByteArray(), 4, InetAddress.getByName("127.0.0.1"), 47999))
    val ab = ByteArray(64); val ap = DatagramPacket(ab, ab.size)
    val ans = runCatching { dq.receive(ap); String(ab, 0, ap.length) }.getOrNull()
    check("discovery answer ($ans)", ans == "HS1!24680|My Phone")
    dq.send(DatagramPacket("junk".toByteArray(), 4, InetAddress.getByName("127.0.0.1"), 47999))
    check("discovery ignores junk", runCatching { dq.receive(ap); false }.getOrDefault(true))
    dr.stop()

    println(if (failures == 0) "ALL PASSED" else "FAILURES: $failures")
    System.exit(if (failures == 0) 0 else 1)
}
