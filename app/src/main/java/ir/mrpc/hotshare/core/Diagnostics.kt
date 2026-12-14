package ir.mrpc.hotshare.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import ir.mrpc.hotshare.host.HostService

/** One line of the built-in self-check: what was tested, the result, and what to do when it is not fine. */
class Check(val title: String, val ok: Boolean, val fix: String)

object Diagnostics {
    private fun granted(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun checks(ctx: Context): List<Check> {
        val s = Strings.system()
        val out = ArrayList<Check>()
        out += Check(s.dgVpn, Net.isVpnActive(ctx), s.dgVpnFix)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        out += Check(s.dgBattery, pm.isIgnoringBatteryOptimizations(ctx.packageName), s.dgBatteryFix)
        if (Build.VERSION.SDK_INT >= 33) out += Check(s.dgNotif, granted(ctx, Manifest.permission.POST_NOTIFICATIONS), s.dgNotifFix)
        if (Build.VERSION.SDK_INT >= 31) out += Check(s.dgBt, granted(ctx, Manifest.permission.BLUETOOTH_CONNECT) && granted(ctx, Manifest.permission.BLUETOOTH_SCAN), s.dgBtFix)
        out += Check(s.dgCamera, granted(ctx, Manifest.permission.CAMERA), s.dgCameraFix)
        val hi = HostService.state.value
        out += Check(s.dgHost, hi.running, s.dgHostFix)
        if (hi.running) out += Check(s.dgHostVpn, hi.vpn, s.dgHostVpnFix)
        if (hi.running) out += Check(s.dgHot, !hi.hot, s.deviceHot)
        return out
    }

    private val secret = Regex("\\d{8}|(code|psk|pass(word)?)=[^&\\s]+", RegexOption.IGNORE_CASE)

    /** Technical report for support: no codes, no passwords, no device names, no traffic. */
    fun report(ctx: Context): String {
        val ver = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        val hi = HostService.state.value
        val b = StringBuilder()
        b.append("HotShare Android $ver\n")
        b.append("${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n\n")
        b.append("[self-check]\n")
        checks(ctx).forEach { b.append(if (it.ok) "OK    " else "FAIL  ").append(it.title).append('\n') }
        b.append("\n[host] running=${hi.running} vpn=${hi.vpn} devices=${hi.devices.size} up=${hi.up} down=${hi.down} error=${hi.error}\n")
        b.append("\n[engine events]\n").append(HostService.eventLog().joinToString("\n"))
        b.append("\n\n[app log]\n").append(AppLog.tail().joinToString("\n"))
        return secret.replace(b.toString(), "***")
    }
}
