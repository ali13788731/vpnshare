package ir.mrpc.hotshare.core

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Remembers how much of the free trial was used, and whether this phone has ever been verified by Bazaar.
 *
 * The record is written to three places and the LARGEST usage wins when they are read back, so deleting one
 * copy (clearing app data, editing a file) does not reset the trial:
 *   1. the app's private preferences,
 *   2. a signed file in the app's private folder,
 *   3. a signed file in the shared Downloads collection (Android 10+). Files an app puts in the shared media
 *      collections stay on the phone when the app is uninstalled, so a re-install finds the old record.
 * Each copy is signed with a key derived from this phone's Android ID, so a copy taken from another phone,
 * or an edited one, is rejected.
 *
 * Honest limit: with no server of our own, someone who wipes the phone, uses a rooted device with a patched app,
 * or manually deletes the shared file (Files app -> Download -> HotShare) can still reset it. Bazaar's own
 * subscription record is the real gate and cannot be reset.
 */
object TrialStore {
    private const val FILE = ".hs_lic"
    private const val MEDIA_NAME = "hotshare-license.dat"
    private const val MEDIA_DIR = "Download/HotShare"
    private const val MEDIA_DIR2 = "Documents/.HotShare"
    private const val FILE2 = "hs_cache.bin"

    class Rec(val used: Long, val verified: Boolean)

    private lateinit var app: Context
    private var key: ByteArray = ByteArray(32)
    @Volatile private var lastMediaWrite = 0L
    @Volatile private var lastMediaUsed = -1L

    fun init(ctx: Context) {
        app = ctx.applicationContext
        val aid = runCatching { Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull().orEmpty()
        key = MessageDigest.getInstance("SHA-256").digest("hs1|$aid|${app.packageName}".toByteArray())
    }

    private fun sign(body: String): String {
        val m = Mac.getInstance("HmacSHA256"); m.init(SecretKeySpec(key, "HmacSHA256"))
        return m.doFinal(body.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun encode(r: Rec): String { val b = "${r.used}|${if (r.verified) 1 else 0}"; return "$b|${sign(b)}" }

    private fun decode(s: String?): Rec? {
        if (s.isNullOrBlank()) return null
        val p = s.trim().split('|')
        if (p.size != 3) return null
        val body = "${p[0]}|${p[1]}"
        if (sign(body) != p[2]) return null
        return Rec(p[0].toLongOrNull()?.coerceAtLeast(0) ?: return null, p[1] == "1")
    }

    /** Reads every copy and merges them: max usage, verified if any copy says so. */
    fun load(spUsed: Long, spVerified: Boolean): Rec {
        var used = spUsed; var ver = spVerified
        val raws = listOf(
            runCatching { File(app.filesDir, FILE).readText() }.getOrNull(),
            runCatching { File(app.noBackupFilesDir, FILE2).readText() }.getOrNull(),
            readMedia(MEDIA_DIR), readMedia(MEDIA_DIR2)
        )
        for (raw in raws) {
            if (raw.isNullOrBlank()) continue
            val r = decode(raw)
            // a copy that exists but fails its signature was edited by hand: the trial counts as used up
            if (r == null) used = maxOf(used, License.TRIAL_BYTES) else { used = maxOf(used, r.used); ver = ver || r.verified }
        }
        return Rec(used, ver)
    }

    /** Writes all copies. The shared one is throttled: only when usage grew by 512 KB / 30 s, or [force]. */
    fun save(r: Rec, force: Boolean = false) {
        runCatching { File(app.filesDir, FILE).writeText(encode(r)) }
        runCatching { File(app.noBackupFilesDir, FILE2).writeText(encode(r)) }
        val now = System.currentTimeMillis()
        if (force || lastMediaUsed < 0 || (r.used - lastMediaUsed >= 512 * 1024 && now - lastMediaWrite > 30_000)) {
            writeMedia(encode(r), MEDIA_DIR); writeMedia(encode(r), MEDIA_DIR2); lastMediaWrite = now; lastMediaUsed = r.used
        }
    }

    // ---- shared copy (survives uninstall on Android 10+) ----
    private fun mediaUri(dir: String): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            val col = if (dir.startsWith("Download")) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")
            app.contentResolver.query(col, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf(MEDIA_NAME, "$dir%"), null)?.use { c ->
                if (c.moveToFirst()) android.content.ContentUris.withAppendedId(col, c.getLong(0)) else null
            }
        }.getOrNull()
    }

    private fun readMedia(dir: String): String? = runCatching {
        val u = mediaUri(dir) ?: return null
        app.contentResolver.openInputStream(u)?.use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull()

    private fun writeMedia(text: String, dir: String) {
        if (Build.VERSION.SDK_INT < 29) return
        runCatching {
            val existing = mediaUri(dir)
            val col = if (dir.startsWith("Download")) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")
            val u = existing ?: app.contentResolver.insert(col, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, MEDIA_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
            }) ?: return
            app.contentResolver.openOutputStream(u, "wt")?.use { it.write(text.toByteArray()) }
        }
    }
}
