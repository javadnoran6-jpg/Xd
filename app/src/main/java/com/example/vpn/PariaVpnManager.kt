package com.example.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import com.example.model.DnsPreset
import com.example.model.KillSwitchStatus
import com.example.model.ServerProfile
import com.example.model.SpeedOptimizationMode
import com.example.model.TrafficStats
import com.example.model.VpnTunnelState
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PariaVpnManager(
    private val context: Context,
    private val speedTestManager: SpeedTestManager
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val backend: GoBackend by lazy { GoBackend(appContext) }

    private val _tunnelState = MutableStateFlow(VpnTunnelState.DISCONNECTED)
    val tunnelState: StateFlow<VpnTunnelState> = _tunnelState.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _killSwitchStatus = MutableStateFlow(KillSwitchStatus())
    val killSwitchStatus: StateFlow<KillSwitchStatus> = _killSwitchStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _reconnectAttempt = MutableStateFlow(0)
    val reconnectAttempt: StateFlow<Int> = _reconnectAttempt.asStateFlow()

    private var activeServer: ServerProfile? = null
    private var activeOptMode: SpeedOptimizationMode = SpeedOptimizationMode.LOW_PING_MOBILE
    private var activeDnsPreset: DnsPreset = DnsPreset.CLOUDFLARE
    private var autoReconnectEnabled: Boolean = true
    private var killSwitchEnabled: Boolean = true
    private var batterySaverEnabled: Boolean = true
    private var uiInForeground: Boolean = true

    @Volatile
    private var userRequestedDisconnect: Boolean = true

    @Volatile
    private var isConnectingOrSwitching: Boolean = false

    private var statsJob: Job? = null
    private var reconnectJob: Job? = null
    private var connectStartMs: Long = 0L
    private var prevRxBytes: Long = 0L
    private var prevTxBytes: Long = 0L
    private var prevSampleTimeMs: Long = 0L

    private var isUnderlyingNetworkAvailable: Boolean = true
    private var fallbackServersProvider: (() -> List<ServerProfile>)? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "paria_wg0"

        override fun onStateChange(newState: Tunnel.State) {
            scope.launch {
                handleBackendStateChange(newState)
            }
        }
    }

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            isUnderlyingNetworkAvailable = true
            if (!userRequestedDisconnect && autoReconnectEnabled &&
                (_tunnelState.value == VpnTunnelState.RECONNECTING ||
                    _tunnelState.value == VpnTunnelState.KILL_SWITCH_LOCKED ||
                    _tunnelState.value == VpnTunnelState.ERROR)
            ) {
                triggerAutoReconnect(reason = "بازگشت اتصال شبکه")
            }
        }

        override fun onLost(network: Network) {
            val activeNetwork = connectivityManager.activeNetwork
            val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
            val stillHasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            if (!stillHasInternet) {
                isUnderlyingNetworkAvailable = false
                if (!userRequestedDisconnect && _tunnelState.value == VpnTunnelState.CONNECTED) {
                    handleUnexpectedDrop("قطع ناگهانی اینترنت دستگاه")
                }
            }
        }
    }

    private val disconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == PariaMonitorService.ACTION_NOTIFICATION_DISCONNECT) {
                disconnect(explicitUserAction = true)
            }
        }
    }

    init {
        registerCallbacks()
        refreshSystemKillSwitchState()
        scope.launch {
            KillSwitchVpnService.isLockdownRunning.collect { running ->
                _killSwitchStatus.update { it.copy(isLockdownActive = running) }
            }
        }
    }

    private fun registerCallbacks() {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
        }

        val filter = IntentFilter(PariaMonitorService.ACTION_NOTIFICATION_DISCONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(disconnectReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(disconnectReceiver, filter)
        }
    }

    fun setFallbackServersProvider(provider: () -> List<ServerProfile>) {
        fallbackServersProvider = provider
    }

    fun setUiForeground(inForeground: Boolean) {
        uiInForeground = inForeground
    }

    fun updatePolicySettings(
        autoReconnect: Boolean,
        killSwitch: Boolean,
        batterySaver: Boolean,
        optMode: SpeedOptimizationMode,
        dnsPreset: DnsPreset
    ) {
        this.autoReconnectEnabled = autoReconnect
        this.killSwitchEnabled = killSwitch
        this.batterySaverEnabled = batterySaver
        this.activeOptMode = optMode
        this.activeDnsPreset = dnsPreset
        _killSwitchStatus.update { it.copy(appKillSwitchEnabled = killSwitch) }
        if (!killSwitch && _killSwitchStatus.value.isLockdownActive) {
            disableKillSwitchLockdown()
            if (_tunnelState.value == VpnTunnelState.KILL_SWITCH_LOCKED) {
                _tunnelState.value = VpnTunnelState.DISCONNECTED
            }
        }
    }

    fun prepareVpnIntent(): Intent? = VpnService.prepare(appContext)

    fun refreshSystemKillSwitchState() {
        val activeVpn = findActiveVpnNetwork()
        var alwaysOn = false
        var lockdown = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && activeVpn != null) {
            // Reflect system lockdown state safely from active VPN service if available
            lockdown = KillSwitchVpnService.isLockdownRunning.value
        }
        _killSwitchStatus.update {
            it.copy(
                appKillSwitchEnabled = killSwitchEnabled,
                isLockdownActive = KillSwitchVpnService.isLockdownRunning.value,
                systemAlwaysOnVpn = alwaysOn,
                systemLockdownEnabled = lockdown
            )
        }
    }

    private fun findActiveVpnNetwork(): Network? {
        return runCatching {
            connectivityManager.activeNetwork?.takeIf { net ->
                connectivityManager.getNetworkCapabilities(net)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrNull()
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(appContext.packageName)
    }

    fun connect(
        server: ServerProfile,
        optMode: SpeedOptimizationMode,
        dnsPreset: DnsPreset
    ) {
        if (!server.isConfigured || server.wireGuardConfigText.isNullOrBlank()) {
            _lastError.value = "کانفیگ معتبر برای سرور ${server.nameFa} ثبت نشده است."
            _tunnelState.value = VpnTunnelState.ERROR
            return
        }
        if (VpnService.prepare(appContext) != null) {
            _lastError.value = "ابتدا مجوز ایجاد تونل VPN را تایید کنید."
            _tunnelState.value = VpnTunnelState.ERROR
            return
        }

        reconnectJob?.cancel()
        userRequestedDisconnect = false
        isConnectingOrSwitching = true
        activeServer = server
        activeOptMode = optMode
        activeDnsPreset = dnsPreset
        _lastError.value = null
        _reconnectAttempt.value = 0
        _tunnelState.value = VpnTunnelState.CONNECTING

        PariaMonitorService.updateNotification(
            appContext,
            "Paria VPN 2.0",
            "در حال اتصال به ${server.nameFa}…"
        )

        scope.launch {
            val result = establishWireGuardTunnel(server, optMode, dnsPreset)
            isConnectingOrSwitching = false
            if (result.isFailure) {
                val msg = result.exceptionOrNull()?.localizedMessage ?: "خطا در برقراری تونل WireGuard"
                _lastError.value = msg
                if (killSwitchEnabled) {
                    engageKillSwitchLockdown("خطای اتصال: $msg")
                } else {
                    _tunnelState.value = VpnTunnelState.ERROR
                    PariaMonitorService.stop(appContext)
                }
                if (autoReconnectEnabled && !userRequestedDisconnect) {
                    triggerAutoReconnect(reason = msg)
                }
            }
        }
    }

    private suspend fun establishWireGuardTunnel(
        server: ServerProfile,
        optMode: SpeedOptimizationMode,
        dnsPreset: DnsPreset
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = server.wireGuardConfigText
                ?: throw IllegalStateException("کانفیگ سرور موجود نیست.")
            val optimizedConfig = WireGuardConfigOptimizer.optimizeConfig(
                rawConfig = raw,
                optimizationMode = optMode,
                dnsPreset = dnsPreset
            ).getOrThrow()

            // Keep KillSwitchVpnService active until GoBackend.setState(UP) atomically replaces
            // the VPN interface in Android OS — eliminating any millisecond leak window.
            backend.setState(tunnel, Tunnel.State.UP, optimizedConfig)
            Unit
        }
    }

    private fun handleBackendStateChange(newState: Tunnel.State) {
        when (newState) {
            Tunnel.State.UP -> {
                isConnectingOrSwitching = false
                disableKillSwitchLockdown()
                _tunnelState.value = VpnTunnelState.CONNECTED
                _lastError.value = null
                _reconnectAttempt.value = 0
                connectStartMs = System.currentTimeMillis()
                prevRxBytes = 0L
                prevTxBytes = 0L
                prevSampleTimeMs = System.currentTimeMillis()
                startStatsLoop()
                val label = activeServer?.nameFa ?: "تونل WireGuard"
                PariaMonitorService.updateNotification(
                    appContext,
                    "Paria VPN 2.0 • متصل",
                    "سرور فعال: $label (Kill Switch: ${if (killSwitchEnabled) "روشن" else "خاموش"})"
                )
            }
            Tunnel.State.DOWN -> {
                statsJob?.cancel()
                if (isConnectingOrSwitching) {
                    return
                }
                if (userRequestedDisconnect) {
                    disableKillSwitchLockdown()
                    _tunnelState.value = VpnTunnelState.DISCONNECTED
                    _trafficStats.value = TrafficStats()
                    PariaMonitorService.stop(appContext)
                } else {
                    handleUnexpectedDrop("تونل VPN به صورت ناگهانی قطع شد")
                }
            }
            Tunnel.State.TOGGLE -> Unit
        }
    }

    private fun handleUnexpectedDrop(reason: String) {
        if (userRequestedDisconnect) return
        statsJob?.cancel()
        if (killSwitchEnabled) {
            engageKillSwitchLockdown(reason)
        } else {
            _tunnelState.value = if (autoReconnectEnabled) VpnTunnelState.RECONNECTING else VpnTunnelState.ERROR
        }

        if (autoReconnectEnabled) {
            triggerAutoReconnect(reason)
        }
    }

    /**
     * Real Kill Switch verification trigger: simulates an unexpected tunnel drop while
     * userRequestedDisconnect = false so KillSwitchVpnService immediately locks device traffic
     * and auto-reconnect restores the WireGuard tunnel.
     */
    fun triggerKillSwitchVerificationDrop() {
        if (_tunnelState.value != VpnTunnelState.CONNECTED) return
        userRequestedDisconnect = false
        scope.launch(Dispatchers.IO) {
            runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
        }
    }

    fun engageKillSwitchLockdown(reason: String) {
        if (VpnService.prepare(appContext) != null) return
        runCatching { KillSwitchVpnService.startLockdown(appContext) }
        _killSwitchStatus.update {
            it.copy(
                appKillSwitchEnabled = true,
                isLockdownActive = true,
                lastTriggeredReason = reason
            )
        }
        _tunnelState.value = VpnTunnelState.KILL_SWITCH_LOCKED
        PariaMonitorService.updateNotification(
            appContext,
            "Kill Switch فعال شد • اینترنت مسدود است",
            "برای جلوگیری از نشت اطلاعات، دسترسی آزاد شبکه قطع شد."
        )
    }

    fun disableKillSwitchLockdown() {
        KillSwitchVpnService.stopLockdown(appContext)
        _killSwitchStatus.update {
            it.copy(isLockdownActive = false)
        }
    }

    private fun triggerAutoReconnect(reason: String) {
        if (reconnectJob?.isActive == true || userRequestedDisconnect) return
        val initialServer = activeServer ?: return

        reconnectJob = scope.launch {
            val delaysMs = listOf(1500L, 3000L, 5000L, 8000L, 12000L)
            var currentTarget = initialServer

            for ((index, waitMs) in delaysMs.withIndex()) {
                if (userRequestedDisconnect) return@launch
                _reconnectAttempt.value = index + 1
                if (!killSwitchEnabled) {
                    _tunnelState.value = VpnTunnelState.RECONNECTING
                }
                PariaMonitorService.updateNotification(
                    appContext,
                    "Paria VPN 2.0 • تلاش مجدد (${index + 1}/${delaysMs.size})",
                    "$reason • ${currentTarget.nameFa}"
                )

                delay(waitMs)
                if (userRequestedDisconnect) return@launch

                // After 2 failed attempts on current node, probe configured servers for fastest fallback
                if (index >= 1) {
                    val candidates = fallbackServersProvider?.invoke()?.filter { it.isConfigured }.orEmpty()
                    if (candidates.size > 1) {
                        val fastest = findFastestReachableServer(candidates)
                        if (fastest != null) {
                            currentTarget = fastest
                            activeServer = fastest
                        }
                    }
                }

                val res = establishWireGuardTunnel(currentTarget, activeOptMode, activeDnsPreset)
                if (res.isSuccess) {
                    _reconnectAttempt.value = 0
                    return@launch
                }
            }

            if (!userRequestedDisconnect) {
                _lastError.value = "اتصال مجدد ناموفق بود. وضعیت شبکه را بررسی کنید."
                if (!killSwitchEnabled) {
                    _tunnelState.value = VpnTunnelState.ERROR
                }
            }
        }
    }

    private suspend fun findFastestReachableServer(candidates: List<ServerProfile>): ServerProfile? {
        var best: ServerProfile? = null
        var bestMs = Int.MAX_VALUE
        for (server in candidates) {
            val host = server.endpointHost ?: continue
            val port = server.endpointPort ?: 51820
            val result = speedTestManager.measurePing(host, port, samples = 2)
            val ms = result.avgMs
            if (ms != null && ms < bestMs) {
                bestMs = ms
                best = server.copy(pingMs = ms, jitterMs = result.jitterMs)
            }
        }
        return best
    }

    fun disconnect(explicitUserAction: Boolean = true) {
        userRequestedDisconnect = explicitUserAction
        reconnectJob?.cancel()
        reconnectJob = null
        statsJob?.cancel()
        statsJob = null
        _reconnectAttempt.value = 0

        scope.launch(Dispatchers.IO) {
            runCatching {
                if (backend.getState(tunnel) == Tunnel.State.UP) {
                    backend.setState(tunnel, Tunnel.State.DOWN, null)
                }
            }
            withContext(Dispatchers.Main.immediate) {
                disableKillSwitchLockdown()
                _tunnelState.value = VpnTunnelState.DISCONNECTED
                _trafficStats.value = TrafficStats()
                _lastError.value = null
                PariaMonitorService.stop(appContext)
            }
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        statsJob = scope.launch {
            var pingTickCounter = 0
            while (_tunnelState.value == VpnTunnelState.CONNECTED) {
                val stats = withContext(Dispatchers.IO) {
                    runCatching { backend.getStatistics(tunnel) }.getOrNull()
                }
                val nowMs = System.currentTimeMillis()
                if (stats != null) {
                    val rx = stats.totalRx()
                    val tx = stats.totalTx()
                    val dtSec = ((nowMs - prevSampleTimeMs) / 1000.0).coerceAtLeast(0.5)
                    val dlRate = if (prevSampleTimeMs > 0 && rx >= prevRxBytes) {
                        ((rx - prevRxBytes) / dtSec).toLong()
                    } else 0L
                    val ulRate = if (prevSampleTimeMs > 0 && tx >= prevTxBytes) {
                        ((tx - prevTxBytes) / dtSec).toLong()
                    } else 0L

                    prevRxBytes = rx
                    prevTxBytes = tx
                    prevSampleTimeMs = nowMs

                    val durationSec = if (connectStartMs > 0) (nowMs - connectStartMs) / 1000L else 0L
                    _trafficStats.update { current ->
                        current.copy(
                            downloadBytesPerSec = dlRate,
                            uploadBytesPerSec = ulRate,
                            totalRxBytes = rx,
                            totalTxBytes = tx,
                            connectedDurationSec = durationSec
                        )
                    }
                }

                // Measure live tunnel latency every ~8 ticks
                if (pingTickCounter % 8 == 0) {
                    val host = activeServer?.endpointHost
                    val port = activeServer?.endpointPort ?: 443
                    if (!host.isNullOrBlank()) {
                        val ping = speedTestManager.measurePing(host, port, samples = 2)
                        if (ping.avgMs != null) {
                            _trafficStats.update { it.copy(activePingMs = ping.avgMs) }
                        }
                    }
                }
                pingTickCounter++

                val intervalMs = when {
                    !uiInForeground && batterySaverEnabled -> 3500L
                    batterySaverEnabled -> 1250L
                    else -> 1000L
                }
                delay(intervalMs)
            }
        }
    }

    fun release() {
        statsJob?.cancel()
        reconnectJob?.cancel()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        runCatching { appContext.unregisterReceiver(disconnectReceiver) }
    }
}
