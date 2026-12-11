package ir.mrpc.hotshare

import android.app.Application
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.core.Prefs

class HotShareApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        ir.mrpc.hotshare.core.AppLog.init(this)
        ir.mrpc.hotshare.core.Net.init(this)
        Connector.init(this)
    }
}
