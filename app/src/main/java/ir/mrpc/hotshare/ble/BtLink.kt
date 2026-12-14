package ir.mrpc.hotshare.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import ir.mrpc.hotshare.core.Wire
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bluetooth data link (no Wi-Fi, no hotspot, no pairing dialog).
 *
 * Android gives apps no way to learn another phone's classic Bluetooth address, but the address a phone is found at
 * over Bluetooth LE is enough for an *LE L2CAP channel* (Android 10+): the host listens on one, publishes its channel
 * number (PSM) in the connection offer, and the receiver connects to it. One such channel carries many SOCKS5
 * connections ([BtMux]); on the host every one of them is handed to the normal local SOCKS5 server, so approvals, limits,
 * statistics and the "VPN only" rule work exactly as on Wi-Fi. The speed of a Bluetooth LE link is far below Wi-Fi
 * (typically some hundreds of KB/s): fine for chat, browsing and maps, slow for video.
 */
object BtLinkProto {
    const val MAGIC = "HSB1"
    const val OP_OPEN = 1
    const val OP_DATA = 2
    const val OP_CLOSE = 3
    const val MAX_STREAMS = 160
    fun supported(): Boolean = Build.VERSION.SDK_INT >= 29
}

enum class BtResult { OK, WRONG_CODE, NOT_APPROVED, FAILED }

/**
 * Many TCP streams over one byte pipe.  Frame: [channel u16][op u8][length u16][payload].
 * Client side ([openLocal] == null): listens on 127.0.0.1 and turns every local connection into a channel.
 * Host side: every OPEN becomes a connection to the local SOCKS5 server.
 */
class BtMux(
    private val input: InputStream,
    private val output: OutputStream,
    private val openLocal: (() -> Socket)?,
    private val onClosed: () -> Unit
) {
    private val streams = ConcurrentHashMap<Int, Socket>()
    private val writeLock = Any()
    private val closed = AtomicBoolean(false)
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "hs-bt").also { it.isDaemon = true } }
    private var bridge: ServerSocket? = null
    private var nextCh = 0

    val alive: Boolean get() = !closed.get()
    /** Client side: the local port that hev-socks5-tunnel talks to. */
    @Volatile var port = 0
        private set

    fun startHost() { pool.execute { readLoop() } }

    fun startClient(): Int {
        val s = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        bridge = s
        port = s.localPort
        pool.execute { readLoop() }
        pool.execute { acceptLoop(s) }
        return port
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { bridge?.close() }
        streams.values.forEach { runCatching { it.close() } }
        streams.clear()
        runCatching { pool.shutdownNow() }
        onClosed()
    }

    private fun send(ch: Int, op: Int, data: ByteArray?, off: Int, len: Int) {
        if (closed.get()) throw IOException("closed")
        val b = ByteArray(5 + len)
        b[0] = (ch shr 8).toByte(); b[1] = ch.toByte(); b[2] = op.toByte(); b[3] = (len shr 8).toByte(); b[4] = len.toByte()
        if (len > 0 && data != null) System.arraycopy(data, off, b, 5, len)
        try {
            synchronized(writeLock) { output.write(b); output.flush() }
        } catch (e: Exception) { close(); throw IOException(e) }
    }

    private fun acceptLoop(s: ServerSocket) {
        try {
            while (!closed.get()) {
                val c = s.accept()
                if (streams.size >= BtLinkProto.MAX_STREAMS) { runCatching { c.close() }; continue }
                c.tcpNoDelay = true
                val ch = synchronized(this) {
                    do { nextCh = nextCh % 65535 + 1 } while (streams.containsKey(nextCh))
                    nextCh
                }
                streams[ch] = c
                try { send(ch, BtLinkProto.OP_OPEN, null, 0, 0) } catch (_: Exception) { break }
                pool.execute { pump(ch, c) }
            }
        } catch (_: Exception) {
        } finally { close() }
    }

    /** local socket -> link */
    private fun pump(ch: Int, s: Socket) {
        val buf = ByteArray(8 * 1024)
        try {
            val i = s.getInputStream()
            while (!closed.get()) {
                val n = i.read(buf)
                if (n < 0) break
                send(ch, BtLinkProto.OP_DATA, buf, 0, n)
            }
        } catch (_: Exception) { }
        closeStream(ch, true)
    }

    private fun closeStream(ch: Int, tell: Boolean) {
        val s = streams.remove(ch) ?: return
        runCatching { s.close() }
        if (tell && !closed.get()) runCatching { send(ch, BtLinkProto.OP_CLOSE, null, 0, 0) }
    }

    /** link -> local sockets */
    private fun readLoop() {
        val inp = DataInputStream(BufferedInputStream(input, 32 * 1024))
        val h = ByteArray(5)
        try {
            while (!closed.get()) {
                inp.readFully(h)
                val ch = ((h[0].toInt() and 0xff) shl 8) or (h[1].toInt() and 0xff)
                val op = h[2].toInt() and 0xff
                val len = ((h[3].toInt() and 0xff) shl 8) or (h[4].toInt() and 0xff)
                val data = if (len > 0) ByteArray(len).also { inp.readFully(it) } else ByteArray(0)
                when (op) {
                    BtLinkProto.OP_OPEN -> {
                        val open = openLocal
                        if (open == null || streams.size >= BtLinkProto.MAX_STREAMS) { runCatching { send(ch, BtLinkProto.OP_CLOSE, null, 0, 0) }; continue }
                        // done right here (a loopback connect takes a moment) so that DATA frames that follow find their socket
                        try {
                            val s = open()
                            streams[ch] = s
                            pool.execute { pump(ch, s) }
                        } catch (_: Exception) { runCatching { send(ch, BtLinkProto.OP_CLOSE, null, 0, 0) } }
                    }
                    BtLinkProto.OP_DATA -> {
                        val s = streams[ch] ?: continue
                        try { s.getOutputStream().write(data); s.getOutputStream().flush() } catch (_: Exception) { closeStream(ch, true) }
                    }
                    BtLinkProto.OP_CLOSE -> closeStream(ch, false)
                }
            }
        } catch (_: Exception) {
        } finally { close() }
    }
}

/** Host side: accepts receivers on an LE L2CAP channel. */
@SuppressLint("MissingPermission")
class BtLinkHost(
    private val ctx: Context,
    private val socksPort: () -> Int,
    private val code: () -> String,
    /** Has the owner let this device (its id) in? (Bluetooth request approved / always allowed / auto-approve) */
    private val allowed: (String) -> Boolean
) {
    @Volatile var psm: Int? = null
        private set
    @Volatile private var server: BluetoothServerSocket? = null
    private val links = CopyOnWriteArrayList<BtMux>()
    private class Fail(var n: Int = 0, var until: Long = 0)
    private val fails = ConcurrentHashMap<String, Fail>()

    val linkCount: Int get() = links.count { it.alive }

    @RequiresApi(29)
    fun start(): Boolean {
        val a = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled } ?: return false
        return try {
            val s = a.listenUsingInsecureL2capChannel()
            server = s
            psm = s.psm
            Thread({ acceptLoop(s) }, "hs-bt-accept").also { it.isDaemon = true }.start()
            true
        } catch (_: Throwable) { false }
    }

    fun stop() {
        runCatching { server?.close() }
        server = null; psm = null
        links.toList().forEach { it.close() }
        links.clear()
    }

    private fun acceptLoop(s: BluetoothServerSocket) {
        while (true) {
            val sock = try { s.accept() } catch (_: Exception) { break }
            Thread({ serve(sock) }, "hs-bt-hello").also { it.isDaemon = true }.start()
        }
    }

    private fun serve(sock: BluetoothSocket) {
        val addr = runCatching { sock.remoteDevice.address }.getOrNull() ?: "?"
        val ready = AtomicBoolean(false)
        try {
            val f = fails[addr]
            if (f != null && f.until > System.currentTimeMillis()) { sock.close(); return }
            // a receiver that does not finish the hello quickly is dropped
            Thread({ try { Thread.sleep(12_000) } catch (_: InterruptedException) {}; if (!ready.get()) runCatching { sock.close() } }, "hs-bt-wd")
                .also { it.isDaemon = true }.start()
            val din = DataInputStream(sock.inputStream)
            val out = DataOutputStream(sock.outputStream)
            val len = din.readUnsignedShort()
            if (len > 400) { sock.close(); return }
            val msg = String(ByteArray(len).also { din.readFully(it) }, Charsets.UTF_8).split('|', limit = 4)
            if (msg.size < 4 || msg[0] != BtLinkProto.MAGIC) { sock.close(); return }
            val id = msg[1]
            if (!Wire.constantTimeEquals(msg[2].toByteArray(), code().toByteArray())) {
                val ff = fails.getOrPut(addr) { Fail() }
                synchronized(ff) { ff.n++; if (ff.n >= 5) { ff.n = 0; ff.until = System.currentTimeMillis() + 300_000 } }
                out.writeByte(0); out.flush(); sock.close(); return
            }
            if (!allowed(id)) { out.writeByte(2); out.flush(); sock.close(); return }
            fails.remove(addr)
            out.writeByte(1); out.flush()
            ready.set(true)
            val holder = arrayOfNulls<BtMux>(1)
            val m = BtMux(sock.inputStream, sock.outputStream, {
                Socket().also { it.connect(InetSocketAddress("127.0.0.1", socksPort()), 2_000); it.tcpNoDelay = true }
            }) { runCatching { sock.close() }; holder[0]?.let { links.remove(it) } }
            holder[0] = m
            links.add(m)
            m.startHost()
        } catch (_: Exception) {
            runCatching { sock.close() }
        }
    }
}

/** Receiver side: one Bluetooth link to one host. */
object BtLinkClient {
    @Volatile private var mux: BtMux? = null
    @Volatile private var sock: BluetoothSocket? = null

    val alive: Boolean get() = mux?.alive == true
    val port: Int get() = mux?.port ?: 0

    fun close() {
        runCatching { mux?.close() }
        runCatching { sock?.close() }
        mux = null; sock = null
    }

    /** Opens the channel, says hello (id + code) and starts the local bridge. */
    @SuppressLint("MissingPermission")
    @RequiresApi(29)
    suspend fun connect(device: BluetoothDevice, psm: Int, id: String, name: String, code: String): BtResult = withContext(Dispatchers.IO) {
        close()
        val ready = AtomicBoolean(false)
        var s: BluetoothSocket? = null
        try {
            val sk = device.createInsecureL2capChannel(psm)
            s = sk
            Thread({ try { Thread.sleep(20_000) } catch (_: InterruptedException) {}; if (!ready.get()) runCatching { sk.close() } }, "hs-bt-wd")
                .also { it.isDaemon = true }.start()
            sk.connect()
            val out = DataOutputStream(sk.outputStream)
            val din = DataInputStream(sk.inputStream)
            val hello = "${BtLinkProto.MAGIC}|$id|$code|${name.replace('|', ' ')}".toByteArray(Charsets.UTF_8)
            out.writeShort(hello.size); out.write(hello); out.flush()
            val r = din.readUnsignedByte()
            ready.set(true)
            when (r) {
                1 -> {
                    sock = sk
                    val m = BtMux(sk.inputStream, sk.outputStream, null) { runCatching { sk.close() } }
                    m.startClient()
                    mux = m
                    BtResult.OK
                }
                0 -> { runCatching { sk.close() }; BtResult.WRONG_CODE }
                2 -> { runCatching { sk.close() }; BtResult.NOT_APPROVED }
                else -> { runCatching { sk.close() }; BtResult.FAILED }
            }
        } catch (_: Throwable) {
            runCatching { s?.close() }
            BtResult.FAILED
        }
    }
}
