package ir.mrpc.hotshare.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The Windows program travels inside this app, in two flavours, each packed together with this very app's APK:
 *  - SETUP: HotShare-Setup.exe (installs for the current Windows user, Start menu entry, removable from "Apps")
 *  - PORTABLE: HotShare.exe (no installation, runs from any folder or USB stick)
 * The APK next to the program lets the computer hand the phone app to other phones.
 * The phone cannot install either; the zip must be copied to a Windows PC.
 */
object WinInstaller {
    enum class Kind(val asset: String, val zip: String) {
        SETUP("HotShare-Setup.exe", "HotShare-Setup.zip"),
        PORTABLE("HotShare.exe", "HotShare-Portable.zip")
    }

    private const val APK_NAME = "HotShare.apk"

    fun available(ctx: Context, kind: Kind): Boolean = runCatching { ctx.assets.open(kind.asset).use { true } }.getOrDefault(false)

    private fun dir(ctx: Context) = File(ctx.cacheDir, "win").apply { mkdirs() }

    private fun readme(fa: Boolean, kind: Kind) = if (fa) {
        if (kind == Kind.SETUP) "هات‌شیر - نسخه‌ی نصبی\r\n۱) فایل HotShare-Setup.exe را اجرا کنید.\r\n۲) فایل HotShare.apk برنامه‌ی گوشی است؛ کنار برنامه نگه داشته می‌شود تا کامپیوتر بتواند آن را به گوشی بدهد.\r\n"
        else "هات‌شیر - نسخه‌ی پرتابل (بدون نصب)\r\n۱) این پوشه را هرجا خواستید بگذارید.\r\n۲) فایل HotShare.exe را اجرا کنید.\r\n۳) فایل HotShare.apk برنامه‌ی گوشی است؛ کنار برنامه بماند.\r\n"
    } else {
        if (kind == Kind.SETUP) "HotShare - installer\r\n1) Run HotShare-Setup.exe.\r\n2) HotShare.apk is the phone app; it stays with the program so the computer can give it to phones.\r\n"
        else "HotShare - portable (no install)\r\n1) Put this folder anywhere.\r\n2) Run HotShare.exe.\r\n3) HotShare.apk is the phone app; keep it next to the program.\r\n"
    }

    /** Builds (and caches) the zip for [kind]. */
    private fun pack(ctx: Context, kind: Kind): File {
        val f = File(dir(ctx), kind.zip)
        val updated = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (f.exists() && f.lastModified() >= updated && f.length() > 0) return f
        val tmp = File(dir(ctx), kind.zip + ".tmp")
        ZipOutputStream(tmp.outputStream().buffered()).use { z ->
            z.putNextEntry(ZipEntry(kind.asset)); ctx.assets.open(kind.asset).use { it.copyTo(z) }; z.closeEntry()
            z.putNextEntry(ZipEntry(APK_NAME)); File(ctx.applicationInfo.sourceDir).inputStream().use { it.copyTo(z) }; z.closeEntry()
            z.putNextEntry(ZipEntry("README.txt")); z.write(readme(Prefs.lang == "fa", kind).toByteArray(Charsets.UTF_8)); z.closeEntry()
        }
        tmp.renameTo(f)
        return f
    }

    fun sizeBytes(ctx: Context, kind: Kind): Long = runCatching { pack(ctx, kind).length() }.getOrDefault(0L)

    /** Copies the zip to a place the user picked (Storage Access Framework). */
    fun saveTo(ctx: Context, kind: Kind, dest: Uri): Boolean = runCatching {
        ctx.contentResolver.openOutputStream(dest)?.use { o -> pack(ctx, kind).inputStream().use { it.copyTo(o) } } != null
    }.getOrDefault(false)

    /** Opens the system share sheet (Bluetooth, Nearby Share, Files, messengers, USB file transfer apps ...). */
    fun share(ctx: Context, kind: Kind) = send(ctx, pack(ctx, kind), "application/zip")

    /** This app itself, for another phone. */
    fun shareApk(ctx: Context) {
        val f = File(dir(ctx), APK_NAME)
        File(ctx.applicationInfo.sourceDir).inputStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        send(ctx, f, "application/vnd.android.package-archive")
    }

    private fun send(ctx: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
