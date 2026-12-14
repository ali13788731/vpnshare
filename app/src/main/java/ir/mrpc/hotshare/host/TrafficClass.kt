package ir.mrpc.hotshare.host

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray

/**
 * What kind of traffic is flowing through the host. Everything here is an ESTIMATE: connections are encrypted, so
 * we only look at (1) the site name the device announces when it opens a secure connection (the "SNI" field,
 * which is sent in clear), (2) the address/extension of plain http requests, (3) the port and (4) how big and how
 * fast a connection is. No content is ever read, stored or logged.
 */
enum class Cat { WEB, IMAGE, VIDEO, DOWNLOAD, SOCIAL, CHAT, OTHER }

object TrafficClass {
    private val video = listOf("googlevideo.com", "youtube.com", "youtu.be", "aparat.com", "filimo.com", "namava.ir", "netflix.com", "nflxvideo.net",
        "twitch.tv", "ttvnw.net", "vimeo.com", "tiktokcdn.com", "tiktokv.com", "byteoversea.com", "hotstar.com", "primevideo.com",
        "disneyplus.com", "dailymotion.com", "telewebion.com", "tamashakhoneh.com", "shahid.net", "cdn.ampproject.org/v")
    private val image = listOf("ytimg.com", "pinimg.com", "imgur.com", "unsplash.com", "staticflickr.com", "giphy.com", "gstatic.com/images",
        "images.", "img.", "image.", "photo.", "thumb", "wallpaper")
    private val download = listOf("dl.google.com", "gvt1.com", "gvt2.com", "windowsupdate.com", "delivery.mp.microsoft.com", "steamcontent.com",
        "download.", "dl.", "dl-", "mirror", "apkpure", "uptodown", "objects.githubusercontent.com", "releases.", "cdn.download", "update.", "updates.",
        "play.googleapis.com", "cafebazaar.ir", "myket.ir", "dropbox.com", "mega.nz", "mediafire.com", "wetransfer.com", "drive.usercontent.google.com")
    private val social = listOf("instagram.com", "facebook.com", "fbcdn.net", "cdninstagram.com", "twitter.com", "x.com", "twimg.com", "snapchat.com",
        "reddit.com", "redd.it", "linkedin.com", "pinterest.com", "threads.net", "tumblr.com")
    private val chat = listOf("telegram.org", "t.me", "telegram.me", "whatsapp.net", "whatsapp.com", "signal.org", "bale.ai", "eitaa.com", "rubika.ir",
        "soroush", "discord.com", "discord.gg", "discordapp.com", "viber.com", "line.me", "wechat.com", "zoom.us", "teams.microsoft.com", "meet.google.com", "skype.com")
    private val mediaCdn = listOf("fbcdn.net", "cdninstagram.com", "twimg.com", "tiktokcdn.com")

    private fun has(h: String, l: List<String>) = l.any { h.contains(it) }

    /** Class decided from the site name alone; null = the name says nothing (the size/speed rules decide). */
    fun byHost(host: String?): Cat? {
        val h = host?.lowercase() ?: return null
        return when {
            has(h, chat) -> Cat.CHAT
            has(h, video) -> Cat.VIDEO
            has(h, download) -> Cat.DOWNLOAD
            has(h, image) -> Cat.IMAGE
            has(h, social) -> Cat.SOCIAL
            else -> null
        }
    }

    fun isMediaCdn(host: String?) = host != null && has(host.lowercase(), mediaCdn)

    /** Extension of a plain-http request path. */
    fun byPath(path: String): Cat? {
        val p = path.substringBefore('?').lowercase()
        return when {
            p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") || p.endsWith(".gif") || p.endsWith(".webp") || p.endsWith(".svg") || p.endsWith(".ico") || p.endsWith(".avif") -> Cat.IMAGE
            p.endsWith(".mp4") || p.endsWith(".m3u8") || p.endsWith(".ts") || p.endsWith(".mkv") || p.endsWith(".webm") || p.endsWith(".mpd") || p.endsWith(".m4s") || p.endsWith(".flv") -> Cat.VIDEO
            p.endsWith(".zip") || p.endsWith(".apk") || p.endsWith(".exe") || p.endsWith(".iso") || p.endsWith(".rar") || p.endsWith(".7z") || p.endsWith(".msi") || p.endsWith(".dmg") || p.endsWith(".pdf") || p.endsWith(".bin") || p.endsWith(".xapk") -> Cat.DOWNLOAD
            else -> null
        }
    }

    /** Site name from the first bytes a device sends: TLS ClientHello (SNI) or an http request (Host: header + path). */
    class Sniffed(val host: String?, val cat: Cat?)

    fun sniff(b: ByteArray, n: Int): Sniffed? {
        if (n < 12) return null
        // TLS handshake record
        if (b[0].toInt() == 0x16 && b[1].toInt() == 0x03) return Sniffed(sniTls(b, n), null)
        // plain http
        if (b[0] == 'G'.code.toByte() || b[0] == 'P'.code.toByte() || b[0] == 'H'.code.toByte() || b[0] == 'C'.code.toByte()) {
            val txt = String(b, 0, minOf(n, 1200), Charsets.ISO_8859_1)
            val first = txt.substringBefore("\r\n")
            val parts = first.split(' ')
            if (parts.size >= 2 && parts[0].length in 3..7 && parts[0].all { it.isUpperCase() }) {
                val host = Regex("(?im)^host:\\s*([^\\r\\n:]+)").find(txt)?.groupValues?.get(1)?.trim()
                return Sniffed(host, byPath(parts[1]))
            }
        }
        return null
    }

    private fun sniTls(b: ByteArray, n: Int): String? = try {
        var p = 5
        if (b[p].toInt() != 0x01) null else {
            p += 4 + 2 + 32                                  // handshake header, version, random
            p += 1 + (b[p].toInt() and 0xff)                 // session id
            p += 2 + (((b[p].toInt() and 0xff) shl 8) or (b[p + 1].toInt() and 0xff))   // cipher suites
            p += 1 + (b[p].toInt() and 0xff)                 // compression
            val extEnd = p + 2 + (((b[p].toInt() and 0xff) shl 8) or (b[p + 1].toInt() and 0xff))
            p += 2
            var found: String? = null
            while (p + 4 <= minOf(extEnd, n) && found == null) {
                val type = ((b[p].toInt() and 0xff) shl 8) or (b[p + 1].toInt() and 0xff)
                val len = ((b[p + 2].toInt() and 0xff) shl 8) or (b[p + 3].toInt() and 0xff)
                p += 4
                if (type == 0 && p + 5 <= n) {
                    val nameLen = ((b[p + 3].toInt() and 0xff) shl 8) or (b[p + 4].toInt() and 0xff)
                    if (p + 5 + nameLen <= n) found = String(b, p + 5, nameLen, Charsets.US_ASCII)
                }
                p += len
            }
            found
        }
    } catch (_: Exception) { null }
}

/** One proxied connection: remembers what it is and re-decides as it grows (a long fast flow is a download or a stream). */
class Flow(@Volatile var host: String?, val port: Int, @Volatile private var hint: Cat?) {
    private val t0 = System.currentTimeMillis()
    @Volatile var bytes = 0L
    @Volatile var sniffed = false
    @Volatile var ip = ""
    @Volatile private var mediaCdn = false

    fun learn(s: TrafficClass.Sniffed?) {
        sniffed = true
        if (s == null) return
        if (s.host != null) { host = s.host; mediaCdn = TrafficClass.isMediaCdn(s.host) }
        hint = s.cat ?: TrafficClass.byHost(s.host) ?: hint
    }

    fun cat(): Cat {
        hint?.let { h ->
            // social / media CDNs carry both small pictures and long videos: size decides
            if (mediaCdn || h == Cat.SOCIAL) return if (bytes > 6L shl 20) Cat.VIDEO else if (mediaCdn) Cat.IMAGE else Cat.SOCIAL
            return h
        }
        if (port == 5222 || port == 5223 || port == 5228 || port == 3478) return Cat.CHAT
        if (port != 80 && port != 443 && port != 8080 && port != 8443) return if (bytes > 20L shl 20) Cat.DOWNLOAD else Cat.OTHER
        // unknown site on the web ports: by size and speed
        val secs = ((System.currentTimeMillis() - t0) / 1000.0).coerceAtLeast(1.0)
        val rate = bytes / secs
        return when {
            bytes < (1L shl 20) -> Cat.WEB
            bytes < (6L shl 20) -> Cat.WEB                    // pages, scripts, a few pictures
            rate > 1_800_000 -> Cat.DOWNLOAD                  // saturates the line
            secs > 25 -> Cat.VIDEO                            // long, steady, not extreme: a stream
            else -> Cat.DOWNLOAD
        }
    }

    fun add(n: Int): Cat { bytes += n; return cat() }
}

/** Totals per class (up + down), per device and per site. Thread-safe, cheap (called for every chunk). */
class TrafficStats {
    private val n = Cat.values().size
    private val totalUp = AtomicLongArray(n)
    private val totalDown = AtomicLongArray(n)
    private val perDev = ConcurrentHashMap<String, AtomicLongArray>()
    private val hosts = ConcurrentHashMap<String, AtomicLong>()
    private val ipHint = ConcurrentHashMap<String, Cat>()
    @Volatile var peakDownBps = 0L
    @Volatile var started = System.currentTimeMillis()

    fun add(dev: String, host: String?, cat: Cat, bytes: Int, upward: Boolean) {
        val i = cat.ordinal
        (if (upward) totalUp else totalDown).addAndGet(i, bytes.toLong())
        perDev.getOrPut(dev) { AtomicLongArray(n) }.addAndGet(i, bytes.toLong())
        if (host != null) {
            if (hosts.size > 600 && !hosts.containsKey(host)) trimHosts()
            hosts.getOrPut(host) { AtomicLong() }.addAndGet(bytes.toLong())
        }
    }

    private fun trimHosts() {
        val keep = hosts.entries.sortedByDescending { it.value.get() }.take(300).map { it.key }.toSet()
        hosts.keys.retainAll(keep)
    }

    fun rememberIp(ip: String, cat: Cat) { if (ipHint.size < 4000) ipHint[ip] = cat }
    fun hintFor(ip: String): Cat? = ipHint[ip]

    fun noteSpeed(downBps: Long) { if (downBps > peakDownBps) peakDownBps = downBps }

    class Snapshot(val bytes: Map<Cat, Long>, val perDevice: Map<String, Map<Cat, Long>>, val topHosts: List<Pair<String, Long>>, val peakDownBps: Long, val sinceMs: Long) {
        val total get() = bytes.values.sum()
    }

    fun snapshot(): Snapshot {
        val all = Cat.values().associateWith { totalUp.get(it.ordinal) + totalDown.get(it.ordinal) }
        val dev = perDev.mapValues { (_, a) -> Cat.values().associateWith { a.get(it.ordinal) } }
        val top = hosts.entries.sortedByDescending { it.value.get() }.take(8).map { it.key to it.value.get() }
        return Snapshot(all, dev, top, peakDownBps, System.currentTimeMillis() - started)
    }
}
