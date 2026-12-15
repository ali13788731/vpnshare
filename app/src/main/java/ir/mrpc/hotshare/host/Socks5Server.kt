package ir.mrpc.hotshare.host

import ir.mrpc.hotshare.core.Wire
import java.io.*
import java.net.*
import java.util.Collections
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** A device that is (or was a moment ago) using this host. The first four fields are the original contract. */
class ClientInfo(
    val ip: String, val name: String, val since: Long, val active: Int,
    val id: String = ip,
    val up: Long = 0, val down: Long = 0,
    val upBps: Long = 0, val downBps: Long = 0,
    val limitBps: Long = 0, val quota: Long = 0,
    val blocked: Boolean = false, val pending: Boolean = false, val highPriority: Boolean = false,
    val latencyMs: Int = -1, val overQuota: Boolean = false, val nearQuota: Boolean = false
)

/** Per-device rules; they survive reconnects (and, via the caller, restarts). 0 = unlimited. */
data class DeviceRule(val limitBps: Long = 0, val quota: Long = 0, val highPriority: Boolean = false, val blocked: Boolean = false)

class ServerConfig(
    /** Maximum simultaneous proxied connections (each needs ~2 threads). */
    val maxSessions: Int = 128,
    val maxPerDevice: Int = 64,
    /** Maximum number of different devices using the host at the same time. */
    val maxDevices: Int = 8,
    /** Allow receivers to reach private ranges (10.x, 192.168.x ...) behind the host's secure connection. Off by default. */
    val allowPrivate: Boolean = false,
    /** Always refuse loopback / link-local / the host's own addresses. Only tests switch this off. */
    val blockLocal: Boolean = true,
    val approvalTimeoutMs: Long = 60_000,
    val maxPreAuth: Int = 48
)

/**
 * SOCKS5 server (RFC 1928 + username/password RFC 1929); password = the 8-digit code. TCP CONNECT + UDP ASSOCIATE.
 *
 * Hardening vs. the first version: bounded threads/connections, escalating per-IP lock-out, destination policy (a receiver can't
 * reach the phone itself or its LAN), per-device accounting, speed/quota limits, kick/block and optional per-device approval.
 * The log never contains the code or any payload.
 */
class Socks5Server(
    private val password: String,
    private val port: Int,
    private val cfg: ServerConfig = ServerConfig(),
    /** Called (on a pool thread, blocking) the first time an unknown device wants to use the internet. true = allow. */
    private val approve: ((id: String, name: String, ip: String) -> Boolean)? = null,
    /** Asked before every outgoing connection; false = refuse (used by "share only the secure connection": no VPN, no sharing). */
    private val exitAllowed: (() -> Boolean)? = null
) {
    val up = AtomicLong()
    val down = AtomicLong()
    val failedAttempts = AtomicInteger()
    /** What kind of traffic goes through (estimate from site names, sizes and speeds; no content is read). */
    val stats = TrafficStats()

    private class Bucket {
        @Volatile var rate = 0L
        private var tokens = 0.0
        private var last = System.nanoTime()
        fun acquire(n: Int) {
            val r = rate
            if (r <= 0) return
            var wait = 0L
            synchronized(this) {
                val t = System.nanoTime()
                tokens = minOf(maxOf(r.toDouble(), 4096.0), tokens + (t - last) / 1e9 * r)
                last = t
                tokens -= n
                if (tokens < 0) wait = (-tokens / r * 1000).toLong()
            }
            if (wait > 0) Thread.sleep(minOf(wait, 5_000))
        }
    }

    private class Dev(val id: String, @Volatile var name: String, @Volatile var ip: String, val since: Long) {
        val up = AtomicLong(); val down = AtomicLong()
        val active = AtomicInteger()
        @Volatile var last = 0L
        @Volatile var rule = DeviceRule()
        val upB = Bucket(); val downB = Bucket()
        val socks: MutableSet<Closeable> = Collections.newSetFromMap(ConcurrentHashMap())
        @Volatile var latency = -1
        @Volatile var lastUp = 0L; @Volatile var lastDown = 0L; @Volatile var lastT = 0L
        @Volatile var upBps = 0L; @Volatile var downBps = 0L
        @Volatile var deniedUntil = 0L
        @Volatile var approved = false
        /** True once the owner let this device through AND it really asked for something (or its tunnel is up). */
        @Volatile var engaged = false
        @Volatile var warned = false
        fun total() = up.get() + down.get()
        fun overQuota() = rule.quota > 0 && total() >= rule.quota
    }

    private val devs = ConcurrentHashMap<String, Dev>()
    private val rules = ConcurrentHashMap<String, DeviceRule>()
    private val approvals = ConcurrentHashMap<String, CompletableFuture<Boolean>>()
    private val globalUp = Bucket(); private val globalDown = Bucket()
    private class Fail(var n: Int, var strikes: Int, var until: Long)
    private val fails = ConcurrentHashMap<String, Fail>()
    private val open: MutableSet<Closeable> = Collections.newSetFromMap(ConcurrentHashMap())
    private val sessions = AtomicInteger()
    private val preAuth = AtomicInteger()
    private val log = ArrayDeque<String>()
    @Volatile private var localAddrs: Set<String> = emptySet()
    @Volatile private var localAddrsAt = 0L
    @Volatile private var server: ServerSocket? = null
    private val pool = ThreadPoolExecutor(0, cfg.maxSessions * 2 + cfg.maxPreAuth + 16, 20, TimeUnit.SECONDS, SynchronousQueue())

    // ---------- public API ----------
    fun clients(): List<ClientInfo> {
        val t = System.currentTimeMillis()
        val out = ArrayList<ClientInfo>()
        for (d in devs.values) {
            val dt = t - d.lastT
            if (d.lastT == 0L) { d.lastT = t; d.lastUp = d.up.get(); d.lastDown = d.down.get() }
            else if (dt >= 500) {
                d.upBps = (d.up.get() - d.lastUp) * 1000 / dt; d.downBps = (d.down.get() - d.lastDown) * 1000 / dt
                d.lastUp = d.up.get(); d.lastDown = d.down.get(); d.lastT = t
            }
            if (d.active.get() == 0 && t - d.last > 9_000 && approvals[d.id]?.isDone != false) { d.upBps = 0; d.downBps = 0 }
            val waiting = approvals[d.id]?.isDone == false
            val shown = (d.engaged && (d.active.get() > 0 || t - d.last < 9_000)) || waiting
            if (!shown) continue
            val r = d.rule
            out += ClientInfo(
                d.ip, d.name, d.since, d.active.get(), d.id, d.up.get(), d.down.get(), d.upBps, d.downBps,
                r.limitBps, r.quota, r.blocked, approvals[d.id]?.isDone == false, r.highPriority, d.latency,
                d.overQuota(), r.quota > 0 && d.total() >= r.quota * 9 / 10
            )
        }
        return out.sortedBy { it.since }
    }

    fun clientCount() = clients().size
    fun eventLog(): List<String> = synchronized(log) { log.toList() }

    fun setRule(id: String, r: DeviceRule) {
        rules[id] = r
        devs[id]?.let { d ->
            d.rule = r; d.upB.rate = r.limitBps; d.downB.rate = r.limitBps; d.warned = false
            if (r.blocked || d.overQuota()) closeDevice(d)
        }
        if (r.blocked) event("device blocked")
    }
    fun ruleOf(id: String) = rules[id] ?: DeviceRule()
    fun setGlobalLimit(bps: Long) { globalUp.rate = bps; globalDown.rate = bps }
    /** Cuts all of a device's connections now; it may reconnect unless it is blocked. */
    fun kick(id: String) { devs[id]?.let { closeDevice(it); event("device disconnected by owner") } }
    fun block(id: String) = setRule(id, ruleOf(id).copy(blocked = true))
    fun unblock(id: String) { setRule(id, ruleOf(id).copy(blocked = false)); devs[id]?.deniedUntil = 0 }
    fun allow(id: String) { devs[id]?.approved = true; approvedIds.add(id) }
    fun isAllowed(id: String) = id in approvedIds || devs[id]?.approved == true
    private val approvedIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    fun start() {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        server = s
        event("server started")
        pool.execute {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                if (preAuth.get() >= cfg.maxPreAuth) { runCatching { c.close() }; continue }
                open.add(c); preAuth.incrementAndGet()
                try {
                    pool.execute {
                        try { handle(c) } catch (_: Exception) {} finally { open.remove(c); runCatching { c.close() } }
                    }
                } catch (_: RejectedExecutionException) {
                    preAuth.decrementAndGet(); open.remove(c); runCatching { c.close() }
                }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }
        approvals.values.forEach { it.complete(false) }
        open.toList().forEach { runCatching { it.close() } }
        devs.values.forEach { d -> d.socks.toList().forEach { runCatching { it.close() } } }
        pool.shutdownNow()
        event("server stopped")
    }

    // ---------- helpers ----------
    private fun now() = System.currentTimeMillis()
    private fun event(m: String) = synchronized(log) { if (log.size >= 200) log.removeFirst(); log.addLast("${java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())} $m") }

    private fun locked(ip: String): Boolean = (fails[ip]?.until ?: 0L) > now()
    private fun fail(ip: String) {
        failedAttempts.incrementAndGet()
        if (fails.size > 1024) { val t = now(); fails.entries.removeIf { it.value.until in 1..t } }
        val f = fails.getOrPut(ip) { Fail(0, 0, 0) }
        synchronized(f) {
            f.n++
            if (f.n >= 5) { f.n = 0; f.strikes++; f.until = now() + minOf(3_600_000L, 60_000L shl minOf(f.strikes - 1, 6)); event("too many wrong codes from $ip: locked") }
        }
    }

    private fun reply(o: OutputStream, code: Int, addr: ByteArray = ByteArray(4), port: Int = 0) {
        o.write(byteArrayOf(5, code.toByte(), 0, 1) + addr + byteArrayOf((port shr 8).toByte(), port.toByte()))
        o.flush()
    }

    private fun readAddr(i: DataInputStream): String = when (i.readUnsignedByte()) {
        1 -> InetAddress.getByAddress(ByteArray(4).also { i.readFully(it) }).hostAddress!!
        3 -> String(ByteArray(i.readUnsignedByte()).also { i.readFully(it) }, Charsets.UTF_8)
        4 -> InetAddress.getByAddress(ByteArray(16).also { i.readFully(it) }).hostAddress!!
        else -> throw IOException("bad atyp")
    }

    private fun refreshLocal() {
        if (now() - localAddrsAt < 5_000) return
        localAddrsAt = now()
        localAddrs = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.map { it.hostAddress.substringBefore('%') }.toSet()
        }.getOrDefault(emptySet())
    }

    /** May a receiver talk to this address? Refuses the phone itself, loopback and (by default) private networks. */
    fun allowedDestination(a: InetAddress): Boolean {
        if (a.isAnyLocalAddress || a.isMulticastAddress) return false
        if (cfg.blockLocal) {
            if (a.isLoopbackAddress || a.isLinkLocalAddress) return false
            refreshLocal()
            if (a.hostAddress.substringBefore('%') in localAddrs) return false
        }
        if (!cfg.allowPrivate) {
            if (a.isSiteLocalAddress) return false
            val b = a.address
            if (b.size == 4 && (b[0].toInt() and 0xff) == 100 && (b[1].toInt() and 0xC0) == 64) return false   // CGNAT 100.64/10
            if (b.size == 16 && (b[0].toInt() and 0xfe) == 0xfc) return false                                    // IPv6 ULA fc00::/7
        }
        return true
    }

    private fun cleanName(n: String) = Wire.safeTake(n.filter { it >= ' ' && it != '\u007f' }.trim(), 24)

    private fun devFor(id: String, name: String, ip: String): Dev {
        val d = devs.getOrPut(id) {
            if (devs.size >= 256) devs.entries.filter { it.value.active.get() == 0 && it.value.rule == DeviceRule() && now() - it.value.last > 60_000 }
                .minByOrNull { it.value.last }?.let { devs.remove(it.key) }
            Dev(id, name, ip, now()).also { n -> rules[id]?.let { r -> n.rule = r; n.upB.rate = r.limitBps; n.downB.rate = r.limitBps } }
        }
        d.name = name; d.ip = ip
        return d
    }

    private fun closeDevice(d: Dev) = d.socks.toList().forEach { runCatching { it.close() } }

    /** Blocks until the owner decided for an unknown device (one question per device, however many connections it opens). */
    private fun authorized(d: Dev): Boolean {
        if (d.rule.blocked || d.overQuota() || now() < d.deniedUntil) return false
        val ask = approve
        if (ask == null || d.approved || d.id in approvedIds) return true
        val f = approvals.computeIfAbsent(d.id) {
            CompletableFuture<Boolean>().also { fut ->
                event("waiting for owner approval: ${d.name}")
                try {
                    pool.execute { fut.complete(runCatching { ask(d.id, d.name, d.ip) }.getOrDefault(false)) }
                } catch (_: RejectedExecutionException) { fut.complete(false) }
            }
        }
        val ok = try { f.get(cfg.approvalTimeoutMs, TimeUnit.MILLISECONDS) } catch (_: Exception) { false }
        if (f.isDone) approvals.remove(d.id, f)
        if (ok) { d.approved = true; approvedIds.add(d.id) } else d.deniedUntil = now() + 300_000
        return ok
    }

    private fun copy(i: InputStream, o: OutputStream, d: Dev, upward: Boolean, flow: Flow? = null) {
        val buf = ByteArray(16 * 1024)
        val dev = if (upward) d.upB else d.downB
        val glob = if (upward) globalUp else globalDown
        while (true) {
            val lim = dev.rate.takeIf { it > 0 } ?: glob.rate
            val n = i.read(buf, 0, if (lim > 0) minOf(buf.size, maxOf(1024L, lim / 8).toInt()) else buf.size)
            if (n < 0) break
            if (d.overQuota() || d.rule.blocked) { closeDevice(d); break }
            dev.acquire(n)
            if (!d.rule.highPriority) glob.acquire(n)
            o.write(buf, 0, n); o.flush()
            (if (upward) d.up else d.down).addAndGet(n.toLong())
            (if (upward) up else down).addAndGet(n.toLong())
            d.last = now()
            if (flow != null) {
                if (upward && !flow.sniffed) { flow.learn(TrafficClass.sniff(buf, n)); flow.host?.let { h -> TrafficClass.byHost(h)?.let { stats.rememberIp(flow.ip, it) } } }
                stats.add(d.id, flow.host, flow.add(n), n, upward)
            }
            if (!d.warned && d.rule.quota > 0 && d.total() >= d.rule.quota * 9 / 10) d.warned = true
        }
    }

    // ---------- protocol ----------
    private fun handle(c: Socket) {
        var counted = true
        try {
            c.tcpNoDelay = true
            val ip = (c.remoteSocketAddress as InetSocketAddress).address.hostAddress ?: return
            if (locked(ip)) return
            c.soTimeout = 8_000
            c.keepAlive = true
            val i = DataInputStream(BufferedInputStream(c.getInputStream()))
            val o = c.getOutputStream()

            if (i.readUnsignedByte() != 5) return
            val methods = ByteArray(i.readUnsignedByte()).also { i.readFully(it) }
            if (!methods.contains(2.toByte())) { o.write(byteArrayOf(5, 0xFF.toByte())); return }
            o.write(byteArrayOf(5, 2)); o.flush()

            if (i.readUnsignedByte() != 1) return
            val user = String(ByteArray(i.readUnsignedByte()).also { i.readFully(it) }, Charsets.UTF_8)
            val pw = ByteArray(i.readUnsignedByte()).also { i.readFully(it) }
            if (!Wire.constantTimeEquals(pw, password.toByteArray())) {
                o.write(byteArrayOf(1, 1)); o.flush(); fail(ip); return
            }
            fails.remove(ip)
            val who = Wire.parseUser(user)
            val id = who.id ?: ip
            val dev = devFor(id, cleanName(who.name ?: ip), ip)
            if (dev.rule.blocked) return                               // silently dropped
            if (dev.active.get() == 0 && devs.values.count { it.id != id && it.active.get() > 0 } >= cfg.maxDevices) {
                event("device limit reached: ${dev.name} refused"); o.write(byteArrayOf(1, 1)); o.flush(); return
            }
            o.write(byteArrayOf(1, 0)); o.flush()

            val t0 = now()
            // Listed as "connected" only when it is approved and either keeps its tunnel alive (live marker) or really asks
            // for something (below). The one-off checks a receiver makes while it is still joining must not count.
            if (who.live && (dev.approved || dev.id in approvedIds || approve == null)) { dev.engaged = true; dev.last = t0 }
            preAuth.decrementAndGet(); counted = false
            if (sessions.incrementAndGet() > cfg.maxSessions || dev.active.get() >= cfg.maxPerDevice) {
                sessions.decrementAndGet()
                i.readUnsignedByte(); i.readUnsignedByte(); i.readUnsignedByte(); readAddr(i); i.readUnsignedShort()
                reply(o, 1); return
            }
            dev.active.incrementAndGet(); dev.socks.add(c)
            try {
                i.readUnsignedByte()                       // VER
                val cmd = i.readUnsignedByte()
                i.readUnsignedByte()                       // RSV
                val host = readAddr(i)
                val dport = i.readUnsignedShort()
                if (!authorized(dev)) { reply(o, 2); return }
                dev.engaged = true; dev.last = now()
                c.soTimeout = 0
                when (cmd) {
                    1 -> tcp(c, i, o, host, dport, dev)
                    3 -> udp(c, ip, i, o, dev)
                    else -> reply(o, 7)
                }
            } finally {
                dev.active.decrementAndGet(); dev.socks.remove(c); sessions.decrementAndGet()
                dev.last = now()
            }
        } finally {
            if (counted) preAuth.decrementAndGet()
        }
    }

    private fun tcp(c: Socket, i: InputStream, o: OutputStream, host: String, port: Int, d: Dev) {
        if (exitAllowed?.invoke() == false) { event("refused: no secure connection on the host"); reply(o, 2); return }
        val addrs = try { InetAddress.getAllByName(host).toList() } catch (_: Exception) { reply(o, 4); return }
        val okAddrs = addrs.filter { allowedDestination(it) }
        if (okAddrs.isEmpty()) { reply(o, 2); return }
        val r = Socket()
        open.add(r); d.socks.add(r)
        try {
            var connected = false
            var refused = false
            val t0 = System.nanoTime()
            val deadline = now() + 12_000
            for (a in okAddrs.take(4)) {
                val left = (deadline - now()).toInt()
                if (left <= 0) break
                try { r.connect(InetSocketAddress(a, port), minOf(left, 6_000)); connected = true; break }
                catch (e: ConnectException) { refused = true }
                catch (_: Exception) { }
                if (r.isClosed) return
            }
            if (!connected) { reply(o, if (refused) 5 else 4); return }
            val ms = ((System.nanoTime() - t0) / 1_000_000).toInt()
            d.latency = if (d.latency < 0) ms else (d.latency * 7 + ms) / 8
            r.tcpNoDelay = true
            r.keepAlive = true
            reply(o, 0)
            val flow = Flow(if (host.any { it.isLetter() } && !host.contains(':')) host else null, port, stats.hintFor(okAddrs.first().hostAddress ?: "")).also { it.ip = okAddrs.first().hostAddress ?: "" }
            pool.execute {
                try { copy(r.getInputStream(), o, d, false, flow) } catch (_: Exception) {}
                runCatching { r.close() }; runCatching { c.close() }
            }
            try { copy(i, r.getOutputStream(), d, true, flow) } catch (_: Exception) {}
        } finally {
            open.remove(r); d.socks.remove(r); runCatching { r.close() }; runCatching { c.close() }
        }
    }

    private fun udp(c: Socket, clientIp: String, i: InputStream, o: OutputStream, d: Dev) {
        val relay = DatagramSocket(0)
        open.add(relay); d.socks.add(relay)
        val local = (c.localAddress as? Inet4Address)?.address ?: ByteArray(4)
        val udpFlows = HashMap<String, Flow>()
        reply(o, 0, local, relay.localPort)

        pool.execute {
            var client: InetSocketAddress? = null
            val buf = ByteArray(65535)
            try {
                while (!relay.isClosed) {
                    val p = DatagramPacket(buf, buf.size)
                    relay.receive(p)
                    val known = client
                    if (p.address.hostAddress == clientIp && (known == null || known.port == p.port)) {
                        val a = InetSocketAddress(p.address, p.port)
                        if (client == null) client = a else if (client != a) continue
                        val dd = p.data; var pos = p.offset
                        if (p.length < 10 || dd[pos + 2] != 0.toByte()) continue   // FRAG != 0 unsupported
                        if (d.overQuota() || d.rule.blocked) { closeDevice(d); break }
                        val atyp = dd[pos + 3].toInt(); pos += 4
                        val host = try {
                            when (atyp) {
                                1 -> { val h = InetAddress.getByAddress(dd.copyOfRange(pos, pos + 4)); pos += 4; h }
                                3 -> { val l = dd[pos].toInt() and 0xff; val n = String(dd, pos + 1, l); pos += 1 + l; InetAddress.getByName(n) }
                                4 -> { val h = InetAddress.getByAddress(dd.copyOfRange(pos, pos + 16)); pos += 16; h }
                                else -> continue
                            }
                        } catch (_: Exception) { continue }
                        if (!allowedDestination(host)) continue
                        if (exitAllowed?.invoke() == false) continue
                        val dport = ((dd[pos].toInt() and 0xff) shl 8) or (dd[pos + 1].toInt() and 0xff); pos += 2
                        val end = p.offset + p.length
                        val n = end - pos
                        d.upB.acquire(n); if (!d.rule.highPriority) globalUp.acquire(n)
                        relay.send(DatagramPacket(dd.copyOfRange(pos, end), n, host, dport))
                        up.addAndGet(n.toLong()); d.up.addAndGet(n.toLong()); d.last = now()
                        val key = host.hostAddress ?: ""
                        if (udpFlows.size > 2000) udpFlows.clear()
                        val fl = udpFlows.getOrPut("$key:$dport") { Flow(null, dport, stats.hintFor(key)) }
                        stats.add(d.id, null, if (dport == 53) Cat.OTHER else fl.add(n), n, true)
                    } else {
                        val to = client ?: continue
                        val src = p.address.address
                        val head = byteArrayOf(0, 0, 0, if (src.size == 4) 1 else 4) + src + byteArrayOf((p.port shr 8).toByte(), p.port.toByte())
                        val out = head + p.data.copyOfRange(p.offset, p.offset + p.length)
                        d.downB.acquire(p.length); if (!d.rule.highPriority) globalDown.acquire(p.length)
                        relay.send(DatagramPacket(out, out.size, to))
                        down.addAndGet(p.length.toLong()); d.down.addAndGet(p.length.toLong()); d.last = now()
                        val key = p.address.hostAddress ?: ""
                        val fl = udpFlows.getOrPut("$key:${p.port}") { Flow(null, p.port, stats.hintFor(key)) }
                        stats.add(d.id, null, if (p.port == 53) Cat.OTHER else fl.add(p.length), p.length, false)
                    }
                }
            } catch (_: Exception) {}
        }
        // while the control TCP connection is open the UDP association lives
        try { while (i.read() != -1) { /* wait */ } } catch (_: Exception) {}
        open.remove(relay); d.socks.remove(relay); relay.close()
    }
}
