package ir.mrpc.hotshare

import android.widget.Toast
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import ir.mrpc.hotshare.ble.NearbyDevice
import ir.mrpc.hotshare.client.ConnError
import ir.mrpc.hotshare.client.ConnFlow
import ir.mrpc.hotshare.client.Connector
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.request.PurchaseRequest
import ir.mrpc.hotshare.core.Gate
import ir.mrpc.hotshare.core.License
import ir.mrpc.hotshare.core.Strings
import ir.mrpc.hotshare.core.Net
import ir.mrpc.hotshare.core.Offer
import ir.mrpc.hotshare.core.Perms
import ir.mrpc.hotshare.core.Prefs
import ir.mrpc.hotshare.host.ApprovalChoice
import ir.mrpc.hotshare.host.HostService
import ir.mrpc.hotshare.ui.*

class MainActivity : ComponentActivity() {

    private var permCallback: ((Boolean) -> Unit)? = null
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        val cb = permCallback
        permCallback = null
        cb?.invoke(r.values.all { it })
    }

    private var afterVpn: (() -> Unit)? = null
    private val vpnLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) afterVpn?.invoke() else Connector.failExternal(ConnError.VPN_DENIED)
        afterVpn = null
    }

    private var btCallback: ((Boolean) -> Unit)? = null
    private val btLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = btCallback
        btCallback = null
        cb?.invoke(r.resultCode == RESULT_OK)
    }

    /**
     * Apps can't switch Bluetooth on silently; Android shows its own "Turn on Bluetooth?" dialog.
     * On Android 12+ that needs the Bluetooth-connect permission first, so we ask for it by ourselves.
     */
    private fun askBluetooth(done: (Boolean) -> Unit = {}) {
        if (Net.bluetoothOn(this)) { done(true); return }
        fun launchDialog() {
            btCallback = done
            val ok = runCatching { btLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.isSuccess
            if (!ok) {
                btCallback = null
                Net.openBluetoothSettings(this)
                done(false)
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            requestPerms(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) { granted -> if (granted) launchDialog() else done(false) }
        } else launchDialog()
    }

    private var locCallback: ((Boolean) -> Unit)? = null
    private val locLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val cb = locCallback
        locCallback = null
        cb?.invoke(r.resultCode == RESULT_OK || Net.locationOn(this))
    }

    /**
     * Turns Location on with Android's own one-tap "Turn on location?" dialog (needs Google Play services).
     * Without it (or if it fails) the phone's Location settings page opens directly.
     */
    private fun askLocation(done: (Boolean) -> Unit = {}) {
        if (Net.locationOn(this)) { done(true); return }
        fun fallback() { Net.openLocationSettings(this); done(false) }
        runCatching {
            val req = com.google.android.gms.location.LocationSettingsRequest.Builder()
                .addLocationRequest(com.google.android.gms.location.LocationRequest.Builder(
                    com.google.android.gms.location.Priority.PRIORITY_LOW_POWER, 10_000L).build())
                .build()
            com.google.android.gms.location.LocationServices.getSettingsClient(this).checkLocationSettings(req)
                .addOnSuccessListener { done(true) }
                .addOnFailureListener { e ->
                    val ex = e as? com.google.android.gms.common.api.ResolvableApiException
                    if (ex == null) fallback()
                    else {
                        locCallback = done
                        val ok = runCatching {
                            locLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(ex.resolution).build())
                        }.isSuccess
                        if (!ok) { locCallback = null; fallback() }
                    }
                }
        }.onFailure { fallback() }
    }

    private fun requestPerms(perms: Array<String>, cb: (Boolean) -> Unit) {
        if (perms.isEmpty() || Perms.has(this, perms)) { cb(true); return }
        permCallback = cb
        permLauncher.launch(perms)
    }

    /** secure connection permission is a system dialog, so it must be asked before the pipeline starts. */
    private fun withVpn(host: String?, via: Boolean, block: () -> Unit) {
        Connector.markStarting(host, via)
        val i = VpnService.prepare(this)
        if (i == null) block() else { afterVpn = block; vpnLauncher.launch(i) }
    }

    /**
     * "Stop sharing" also switches Bluetooth off. Android 13+ shows its own confirmation; Wi-Fi and the phone's
     * system hotspot can't be switched off by apps at all, the turn-off sheet takes the user to them.
     */
    @Suppress("DEPRECATION", "MissingPermission")
    fun turnOffBluetooth() {
        if (!Net.bluetoothOn(this)) return
        runCatching {
            if (Build.VERSION.SDK_INT < 33) getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.disable()
            else if (Perms.has(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT)))
                startActivity(Intent("android.bluetooth.adapter.action.REQUEST_DISABLE"))
        }
    }

    private val payment by lazy {
        Payment(this, PaymentConfiguration(if (BuildConfig.BAZAAR_RSA.isNotEmpty()) SecurityCheck.Enable(BuildConfig.BAZAAR_RSA) else SecurityCheck.Disable))
    }

    /** Opens Bazaar's own payment page for one subscription; afterwards Bazaar is asked right away what the account holds. */
    private fun buy(sku: String, onMsg: (String) -> Unit) {
        val s = Strings.system()
        payment.connect {
            connectionFailed { onMsg(s.subNoBazaar) }
            connectionSucceed {
                payment.subscribeProduct(activityResultRegistry, PurchaseRequest(sku)) {
                    purchaseSucceed { License.checkAsync() }
                    purchaseFailed { onMsg(s.subFail) }
                    failedToBeginFlow { onMsg(s.subFail) }
                }
            }
        }
    }

    private val actions by lazy {
        Actions(
            startHost = {
                // permissions -> Bluetooth prompt (so nearby phones can see us) -> start. QR / code still work if Bluetooth is declined.
                requestPerms(Perms.hostAll()) {
                    if (Prefs.method == "bt") askBluetooth { HostService.start(this) }
                    else HostService.start(this)
                }
            },
            stopHost = { HostService.stop(this) },
            connectDevice = { d: NearbyDevice, h: BluetoothDevice? ->
                if (h == null) Connector.failExternal(ConnError.BLE)
                else withVpn(d.name, true) { Connector.connectDevice(d, h) }
            },
            connectOffer = { o: Offer -> withVpn(o.name, false) { Connector.connectOffer(o) } },
            connectCode = { c: String -> withVpn(null, false) { Connector.connectCode(c) } },
            requestPerms = { p, cb -> requestPerms(p, cb) },
            enableBluetooth = { askBluetooth() },
            enableLocation = { cb -> askLocation(cb) },
            buy = { sku, cb -> buy(sku, cb) }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HotShareTheme { AppRoot(actions) } }
    }
}

@Composable
private fun AppRoot(actions: Actions) {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    val stack = remember { SnapshotStateList<Screen>().apply { add(Screen.SPLASH) } }
    val current = stack.last()

    // the three tabs are pages of one pager: swipe sideways, the page turns like a sheet of paper
    val tabs = remember { listOf(Screen.HOME, Screen.GUIDE, Screen.MENU) }
    val pager = rememberPagerState(initialPage = 0) { tabs.size }
    val uiScope = rememberCoroutineScope()
    LaunchedEffect(current) {
        val idx = tabs.indexOf(current)
        if (idx >= 0 && pager.currentPage != idx) pager.animateScrollToPage(idx)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { p ->
            val t = tabs[p]
            if (stack.lastOrNull()?.tab == true && stack.last() != t) { stack.clear(); stack.add(Screen.HOME); if (t != Screen.HOME) stack.add(t) }
        }
    }

    val sNow = rememberUpdatedState(LocalStrings.current)
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val nav = remember {
        Nav(
            go = { target ->
                // one device does either sharing or receiving, never both
                val sharing = HostService.state.value.running
                val receiving = Connector.flow.value.let { it is ConnFlow.Done || it is ConnFlow.Working || it is ConnFlow.NeedWifi }
                when {
                    target == Screen.HOST && receiving -> Toast.makeText(activity, sNow.value.lockedByReceive, Toast.LENGTH_LONG).show()
                    (target == Screen.RECEIVE || target == Screen.SCAN) && sharing -> Toast.makeText(activity, sNow.value.lockedByShare, Toast.LENGTH_LONG).show()
                    else -> {
                        if (!target.tab) holder.removeState(target.name) // a screen opened anew starts at its top
                        stack.add(target)
                    }
                }
            },
            back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
            tab = { t -> stack.clear(); stack.add(Screen.HOME); if (t != Screen.HOME) stack.add(t) }
        )
    }
    /** Non-null while the code keypad is open: the device picked on the radar (or no particular one). */
    var codeFor by remember { mutableStateOf<Pair<String?, String?>?>(null) }
    var showTurnOff by remember { mutableStateOf(false) }
    val hostInfo by HostService.state.collectAsState()
    val flow by Connector.flow.collectAsState()
    val pending by HostService.pending.collectAsState()

    // sharing just ended (button or notification): switch off what we can, offer the rest
    var wasSharing by remember { mutableStateOf(hostInfo.running) }
    LaunchedEffect(hostInfo.running) {
        if (wasSharing && !hostInfo.running && hostInfo.error == null && !switchingMethod) {
            if (Prefs.turnOffOnStop) { activity.turnOffBluetooth(); delay(1500); showTurnOff = true }
        }
        wasSharing = hostInfo.running
    }

    BackHandler(enabled = current != Screen.SPLASH && current != Screen.HOME) {
        if (current == Screen.CONNECT) {
            when (flow) {
                is ConnFlow.Working, is ConnFlow.NeedWifi -> { Connector.cancel(); nav.back() }
                is ConnFlow.Failed -> { Connector.reset(); nav.back() }
                is ConnFlow.Done -> nav.tab(Screen.HOME)   // stays connected, runs in the background
                else -> nav.back()
            }
        } else nav.back()
    }
    // keep screen awake while sharing / connected
    val active = hostInfo.running || flow is ConnFlow.Done || flow is ConnFlow.Working || flow is ConnFlow.NeedWifi
    LaunchedEffect(active, Prefs.keepScreenOn) {
        if (active && Prefs.keepScreenOn) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    run {
        AuroraBackground {
            // Content on top, fixed bottom bar underneath: they never overlap.
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = current,
                        transitionSpec = {
                            if (initialState == Screen.SPLASH) fadeIn(tween(500)) togetherWith fadeOut(tween(300))
                            else if (targetState.tab && initialState.tab) fadeIn(tween(250)) togetherWith fadeOut(tween(150))
                            else if (!targetState.tab && initialState.tab || (!targetState.tab && !initialState.tab && targetState.ordinal > initialState.ordinal))
                                (slideInHorizontally(tween(380)) { it / 3 } + fadeIn(tween(380))) togetherWith (slideOutHorizontally(tween(380)) { -it / 4 } + fadeOut(tween(250)))
                            else (slideInHorizontally(tween(380)) { -it / 3 } + fadeIn(tween(380))) togetherWith (slideOutHorizontally(tween(380)) { it / 4 } + fadeOut(tween(250)))
                        },
                        contentKey = { if (it.tab) Screen.HOME else it },
                        label = "screens"
                    ) { scr ->
                        // each screen keeps its scroll position while another one is open on top of it
                        holder.SaveableStateProvider(if (scr.tab) "tabs" else scr.name) {
                        Box(Modifier.fillMaxSize()) {
                            when (scr) {
                                Screen.HOME, Screen.GUIDE, Screen.MENU -> TabPager(pager, tabs, holder) { t ->
                                    when (t) {
                                        Screen.HOME -> HomeScreen(nav, actions)
                                        Screen.GUIDE -> GuideScreen(nav)
                                        else -> MenuScreen(nav)
                                    }
                                }
                                Screen.SPLASH -> Splash {
                                    stack.clear(); stack.add(Screen.HOME)
                                }
                                Screen.SET_SHARE -> ShareSettingsScreen(nav, actions)
                                Screen.SET_LOOK -> LookSettingsScreen(nav)
                                Screen.SET_GENERAL -> GeneralSettingsScreen(nav)
                                Screen.HOST -> if (hostInfo.running) HostScreen(nav, actions) else Wizard(false, nav, actions) {}
                                Screen.RECEIVE -> {
                                    var ready by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(flow !is ConnFlow.Idle) }
                                    if (ready) ReceiveScreen(nav, actions) { ip, name -> codeFor = ip to name }
                                    else Wizard(true, nav, actions) { ready = true }
                                }
                                Screen.SCAN -> ScannerScreen(nav) { offer ->
                                    // replace scanner by the connect screen
                                    stack.removeAt(stack.lastIndex); stack.add(Screen.CONNECT)
                                    actions.connectOffer(offer)
                                }
                                Screen.CONNECT -> ConnectScreen(nav, actions)
                                Screen.ABOUT -> AboutScreen(nav)
                                Screen.WINDOWS -> WindowsScreen(nav)
                                Screen.DIAG -> DiagnosticsScreen(nav)
                                Screen.SETUP -> SetupScreen(nav, actions)
                                Screen.PRIVACY -> PrivacyScreen(nav)
                                Screen.SUBSCRIBE -> SubscribeScreen(nav, actions)
                                Screen.MONITOR -> MonitorScreen(nav)
                            }
                        }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = current.tab,
                    enter = slideInVertically(tween(300)) { it } + fadeIn(),
                    exit = slideOutVertically(tween(200)) { it } + fadeOut()
                ) { BottomNavBar(tabs[pager.currentPage], { t -> uiScope.launch { pager.animateScrollToPage(tabs.indexOf(t)) } }, progress = pager.currentPage + pager.currentPageOffsetFraction) }

                // screens without the bar keep a clean gap above the phone's own navigation bar
                AnimatedVisibility(visible = !current.tab && current != Screen.SPLASH && current != Screen.SCAN) {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }

            codeFor?.let { (ip, name) ->
                CodeSheet(onDismiss = { codeFor = null }, onSubmit = { code ->
                    codeFor = null
                    if (stack.last() != Screen.CONNECT) stack.add(Screen.CONNECT)
                    if (ip == null) actions.connectCode(code) else actions.connectOffer(Offer(ip, code, name = name))
                })
            }
            if (showTurnOff && !hostInfo.running) TurnOffSheet { showTurnOff = false }

            // hard lock: first start without Bazaar, Bazaar silent for too long, or trial over without a subscription
            if (current != Screen.SPLASH && License.gate != Gate.OK) GateScreen(License.gate, actions)

            if (current != Screen.SPLASH) LinkGuard(actions, nav)

            pending?.let { req ->
                ApprovalDialog(
                    req.name, req.canRemember,
                    onOnce = { req.result.complete(ApprovalChoice.ONCE) },
                    onAlways = { req.result.complete(ApprovalChoice.ALWAYS) },
                    onDeny = { req.result.complete(ApprovalChoice.DENY) }
                )
            }
        }
    }

    // when a connection starts from the radar, jump to the progress screen
    LaunchedEffect(flow) {
        if (flow is ConnFlow.Working && stack.last() == Screen.RECEIVE) stack.add(Screen.CONNECT)
    }
}


/** The three tabs as pages. A page being swiped away folds like a sheet: it turns around the edge next to its neighbour, shrinks a little and fades. */
@Composable
private fun TabPager(
    state: androidx.compose.foundation.pager.PagerState,
    tabs: List<Screen>,
    holder: androidx.compose.runtime.saveable.SaveableStateHolder,
    page: @Composable (Screen) -> Unit
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    HorizontalPager(state, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { tabs[it].name }) { i ->
        val offset = (state.currentPage - i) + state.currentPageOffsetFraction   // 0 = in front, +-1 = one page away
        val a = kotlin.math.abs(offset).coerceIn(0f, 1f)
        val onLeft = if (rtl) offset < 0 else offset > 0
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                cameraDistance = 14f * density
                transformOrigin = TransformOrigin(if (onLeft) 1f else 0f, 0.5f)
                rotationY = (if (onLeft) 1f else -1f) * 38f * a
                val sc = 1f - 0.08f * a
                scaleX = sc; scaleY = sc
                alpha = 1f - 0.65f * a
            }
        ) { holder.SaveableStateProvider("tab-" + tabs[i].name) { page(tabs[i]) } }
    }
}
