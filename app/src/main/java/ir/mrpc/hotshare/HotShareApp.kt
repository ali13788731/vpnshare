package ir.mrpc.hotshare

import android.app.Application
import ir.mrpc.hotshare.client.ClientTunnelService
import ir.mrpc.hotshare.client.Connector
import ir.mrpc.hotshare.core.License
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.host.HostService

class HotShareApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        ir.mrpc.hotshare.core.AppLog.init(this)
        ir.mrpc.hotshare.core.Net.init(this)
        Connector.init(this)
        // when Bazaar says "no access" (trial over, subscription ended, no answer) everything that runs is stopped at once
        License.onBlocked = {
            runCatching { HostService.stop(this) }
            runCatching { Connector.cancel() }
            runCatching { ClientTunnelService.stop(this) }
        }
        License.init(this)
    }
}
