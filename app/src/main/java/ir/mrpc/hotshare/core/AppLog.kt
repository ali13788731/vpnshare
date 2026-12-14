package ir.mrpc.hotshare.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small size-capped log kept on the phone for troubleshooting. Never receives codes, passwords or traffic. */
object AppLog {
    @Volatile private var file: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun init(ctx: Context) { file = File(ctx.filesDir, "hotshare.log") }

    @Synchronized fun i(msg: String) {
        val f = file ?: return
        runCatching {
            if (f.length() > 200_000) f.renameTo(File(f.path + ".1"))
            f.appendText("${fmt.format(Date())} ${msg.take(300)}\n")
        }
    }

    fun tail(n: Int = 150): List<String> = runCatching { file?.readLines()?.takeLast(n) }.getOrNull().orEmpty()
}
