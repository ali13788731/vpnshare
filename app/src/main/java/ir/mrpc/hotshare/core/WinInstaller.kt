package ir.mrpc.hotshare.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/**
 * The real Windows installer (HotShare-Setup.exe) is packed inside this app (assets). The phone can save it to its
 * storage or hand it to any transfer app; the phone itself can NOT install it - it must be copied to a Windows PC.
 */
object WinInstaller {
    const val ASSET = "HotShare-Setup.exe"

    fun available(ctx: Context): Boolean = runCatching { ctx.assets.open(ASSET).use { true } }.getOrDefault(false)

    private fun cached(ctx: Context): File {
        val dir = File(ctx.cacheDir, "win").apply { mkdirs() }
        val f = File(dir, ASSET)
        val expected = runCatching { ctx.assets.openFd(ASSET).use { it.length } }.getOrDefault(-1L)
        // (compressed assets have no fd length: fall back to copying when the file is missing)
        val updated = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (!f.exists() || f.lastModified() < updated || (expected > 0 && f.length() != expected)) {
            ctx.assets.open(ASSET).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        }
        return f
    }

    fun sizeBytes(ctx: Context): Long = runCatching { cached(ctx).length() }.getOrDefault(0L)

    fun sha256(ctx: Context): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        cached(ctx).inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    /** Copies the installer to a place the user picked (Storage Access Framework). */
    fun saveTo(ctx: Context, dest: Uri): Boolean = runCatching {
        ctx.contentResolver.openOutputStream(dest)?.use { o -> cached(ctx).inputStream().use { it.copyTo(o) } } != null
    }.getOrDefault(false)

    /** Opens the system share sheet (Bluetooth, Nearby Share, Files, messengers, USB file transfer apps ...). */
    fun share(ctx: Context) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", cached(ctx))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, ASSET).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
