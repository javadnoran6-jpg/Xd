package com.example.ui

import android.app.Application
import android.content.Intent
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PariaPreferencesRepository
import com.example.model.DnsPreset
import com.example.model.KillSwitchStatus
import com.example.model.PariaPreferences
import com.example.model.ServerCountry
import com.example.model.ServerProfile
import com.example.model.SpeedOptimizationMode
import com.example.model.SpeedTestStage
import com.example.model.SpeedTestState
import com.example.model.TrafficStats
import com.example.model.VpnTunnelState
import com.example.vpn.PariaVpnManager
import com.example.vpn.SpeedTestManager
import com.example.vpn.WarpProvisioner
import com.example.vpn.WireGuardConfigOptimizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PariaUiState(
    val servers: List<ServerProfile> = emptyList(),
    val selectedServerId: String = "warp_auto",
    val tunnelState: VpnTunnelState = VpnTunnelState.DISCONNECTED,
    val trafficStats: TrafficStats = TrafficStats(),
    val killSwitchStatus: KillSwitchStatus = KillSwitchStatus(),
    val speedTestState: SpeedTestState = SpeedTestState(),
    val preferences: PariaPreferences = PariaPreferences(),
    val lastError: String? = null,
    val reconnectAttempt: Int = 0,
    val isBatteryOptimizationIgnored: Boolean = true,
    val statusBannerMessage: String? = null,
    val isProvisioningServer: Boolean = false
) {
    val selectedServer: ServerProfile?
        get() = servers.firstOrNull { it.id == selectedServerId } ?: servers.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PariaPreferencesRepository(application)
    private val speedTestManager = SpeedTestManager()
    private val warpProvisioner = WarpProvisioner()
    val vpnManager = PariaVpnManager(application, speedTestManager)

    private val pingMetricsMap = MutableStateFlow<Map<String, ServerTelemetryOverlay>>(emptyMap())
    private val speedTestState = MutableStateFlow(SpeedTestState())
    private val statusBanner = MutableStateFlow<String?>(null)
    private val batteryIgnored = MutableStateFlow(vpnManager.isBatteryOptimizationIgnored())
    private val provisioningWarp = MutableStateFlow(false)

    private var speedTestJob: Job? = null

    private val serversFlow = combine(
        prefsRepo.preferencesFlow,
        pingMetricsMap
    ) { prefs, overlays ->
        buildServerList(prefs, overlays)
    }

    private val diagnosticsFlow = combine(
        vpnManager.lastError,
        vpnManager.reconnectAttempt,
        batteryIgnored,
        statusBanner,
        provisioningWarp
    ) { err, attempt, batteryOk, banner, provisioning ->
        DiagnosticsBundle(err, attempt, batteryOk, banner, provisioning)
    }

    val uiState: StateFlow<PariaUiState> = combine(
        serversFlow,
        prefsRepo.preferencesFlow,
        vpnManager.tunnelState,
        vpnManager.trafficStats,
        vpnManager.killSwitchStatus,
        speedTestState,
        diagnosticsFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val servers = values[0] as List<ServerProfile>
        val prefs = values[1] as PariaPreferences
        val tunnelState = values[2] as VpnTunnelState
        val stats = values[3] as TrafficStats
        val ks = values[4] as KillSwitchStatus
        val speed = values[5] as SpeedTestState
        val diag = values[6] as DiagnosticsBundle

        PariaUiState(
            servers = servers,
            selectedServerId = prefs.selectedServerId,
            tunnelState = tunnelState,
            trafficStats = stats,
            killSwitchStatus = ks,
            speedTestState = speed,
            preferences = prefs,
            lastError = diag.lastError,
            reconnectAttempt = diag.reconnectAttempt,
            isBatteryOptimizationIgnored = diag.batteryOk,
            statusBannerMessage = diag.banner,
            isProvisioningServer = diag.provisioning
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PariaUiState()
    )

    init {
        vpnManager.setFallbackServersProvider { uiState.value.servers }
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                vpnManager.updatePolicySettings(
                    autoReconnect = prefs.autoReconnect,
                    killSwitch = prefs.killSwitchEnabled,
                    batterySaver = prefs.batterySaverMode,
                    optMode = prefs.optimizationMode,
                    dnsPreset = prefs.dnsPreset
                )
            }
        }
        viewModelScope.launch {
            val initialPrefs = prefsRepo.preferencesFlow.first()
            if (initialPrefs.warpConfigText.isNullOrBlank() || initialPrefs.warpPoolConfigsJson.isBlank()) {
                provisionAndConnectWarp(autoConnect = false, onNeedVpnPermission = {})
            } else {
                pingAllConfiguredServers()
            }
        }
    }

    private fun decodePoolMap(poolJson: String): Map<String, String> {
        if (poolJson.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        poolJson.lines()
            .filter { it.contains(":::") }
            .forEach { line ->
                val parts = line.split(":::", limit = 2)
                if (parts.size == 2) {
                    val decoded = runCatching {
                        String(Base64.decode(parts[1], Base64.DEFAULT), Charsets.UTF_8)
                    }.getOrNull()
                    if (!decoded.isNullOrBlank()) {
                        result[parts[0]] = decoded
                    }
                }
            }
        return result
    }

    private fun buildServerList(
        prefs: PariaPreferences,
        overlays: Map<String, ServerTelemetryOverlay>
    ): List<ServerProfile> {
        val warpConfig = prefs.warpConfigText?.takeIf { it.isNotBlank() }
        val warpInfo = warpConfig?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }
        val poolMap = decodePoolMap(prefs.warpPoolConfigsJson)

        val secretDe = WireGuardConfigOptimizer.getBuildSecretDeConfig()
        val secretUs = WireGuardConfigOptimizer.getBuildSecretUsConfig()

        val deConfig = prefs.deConfigText?.takeIf { it.isNotBlank() } ?: secretDe
        val usConfig = prefs.usConfigText?.takeIf { it.isNotBlank() } ?: secretUs

        val deInfo = deConfig?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }
        val usInfo = usConfig?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }

        val edge2Conf = poolMap["warp_edge_2"]
        val edge2Info = edge2Conf?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }
        val edge3Conf = poolMap["warp_edge_3"]
        val edge3Info = edge3Conf?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }
        val edge4Conf = poolMap["warp_edge_4"]
        val edge4Info = edge4Conf?.let { WireGuardConfigOptimizer.extractEndpointInfo(it) }

        val baseList = mutableListOf(
            ServerProfile(
                id = "warp_auto",
                nameFa = "خودکار ۱ — سریع‌ترین مسیر (پورت 2408)",
                country = ServerCountry.CLOUDFLARE_AUTO,
                cityFa = "بهینه همه اپراتورها و اینستاگرام",
                wireGuardConfigText = warpConfig,
                endpointHost = warpInfo?.host,
                endpointPort = warpInfo?.port
            ).applyOverlay(overlays["warp_auto"]),
            ServerProfile(
                id = "warp_edge_2",
                nameFa = "خودکار ۲ — بهینه رایتل و ایرانسل (پورت 500)",
                country = ServerCountry.CLOUDFLARE_AUTO,
                cityFa = "لبه Cloudflare • عبور پایدار موبایل",
                wireGuardConfigText = edge2Conf,
                endpointHost = edge2Info?.host,
                endpointPort = edge2Info?.port
            ).applyOverlay(overlays["warp_edge_2"]),
            ServerProfile(
                id = "warp_edge_3",
                nameFa = "خودکار ۳ — همراه اول و وای‌فای (پورت 4500)",
                country = ServerCountry.CLOUDFLARE_AUTO,
                cityFa = "لبه Cloudflare • ضد تأخیر NAT",
                wireGuardConfigText = edge3Conf,
                endpointHost = edge3Info?.host,
                endpointPort = edge3Info?.port
            ).applyOverlay(overlays["warp_edge_3"]),
            ServerProfile(
                id = "warp_edge_4",
                nameFa = "خودکار ۴ — پشتیبان خودکار (پورت 1701)",
                country = ServerCountry.CLOUDFLARE_AUTO,
                cityFa = "لبه Cloudflare • سوئیچ خودکار Failover",
                wireGuardConfigText = edge4Conf,
                endpointHost = edge4Info?.host,
                endpointPort = edge4Info?.port
            ).applyOverlay(overlays["warp_edge_4"]),
            ServerProfile(
                id = "de_primary",
                nameFa = "آلمان — فرانکفورت",
                country = ServerCountry.GERMANY,
                cityFa = "فرانکفورت",
                wireGuardConfigText = deConfig,
                endpointHost = deInfo?.host,
                endpointPort = deInfo?.port,
                isFromSecret = prefs.deConfigText.isNullOrBlank() && secretDe != null
            ).applyOverlay(overlays["de_primary"]),
            ServerProfile(
                id = "us_primary",
                nameFa = "آمریکا — نیویورک",
                country = ServerCountry.USA,
                cityFa = "نیویورک",
                wireGuardConfigText = usConfig,
                endpointHost = usInfo?.host,
                endpointPort = usInfo?.port,
                isFromSecret = prefs.usConfigText.isNullOrBlank() && secretUs != null
            ).applyOverlay(overlays["us_primary"])
        )

        prefs.customServersJson.lines()
            .filter { it.contains(":::") }
            .forEachIndexed { idx, line ->
                val parts = line.split(":::", limit = 2)
                if (parts.size == 2) {
                    val id = parts[0]
                    val decoded = runCatching {
                        String(Base64.decode(parts[1], Base64.DEFAULT), Charsets.UTF_8)
                    }.getOrNull()
                    if (!decoded.isNullOrBlank()) {
                        val info = WireGuardConfigOptimizer.extractEndpointInfo(decoded)
                        baseList.add(
                            ServerProfile(
                                id = id,
                                nameFa = "سرور سفارشی ${idx + 1}",
                                country = ServerCountry.CUSTOM,
                                cityFa = info.host ?: "سفارشی",
                                wireGuardConfigText = decoded,
                                endpointHost = info.host,
                                endpointPort = info.port
                            ).applyOverlay(overlays[id])
                        )
                    }
                }
            }

        return baseList
    }

    private fun ServerProfile.applyOverlay(overlay: ServerTelemetryOverlay?): ServerProfile {
        if (overlay == null) return this
        return copy(
            pingMs = overlay.pingMs,
            jitterMs = overlay.jitterMs,
            lastDownloadMbps = overlay.downloadMbps ?: lastDownloadMbps,
            lastUploadMbps = overlay.uploadMbps ?: lastUploadMbps,
            isPinging = overlay.isPinging,
            pingError = overlay.pingError
        )
    }

    fun prepareVpnIntent(): Intent? = vpnManager.prepareVpnIntent()

    fun selectServer(serverId: String) {
        viewModelScope.launch {
            prefsRepo.setSelectedServerId(serverId)
            val currentState = uiState.value.tunnelState
            val server = uiState.value.servers.firstOrNull { it.id == serverId }
            if (currentState == VpnTunnelState.CONNECTED && server != null && server.isConfigured) {
                vpnManager.connect(
                    server = server,
                    optMode = uiState.value.preferences.optimizationMode,
                    dnsPreset = uiState.value.preferences.dnsPreset
                )
            }
        }
    }

    fun connectOrDisconnect(onNeedVpnPermission: (Intent) -> Unit, onNeedConfig: (ServerProfile) -> Unit) {
        val state = uiState.value
        if (state.tunnelState == VpnTunnelState.CONNECTED ||
            state.tunnelState == VpnTunnelState.CONNECTING ||
            state.tunnelState == VpnTunnelState.RECONNECTING
        ) {
            vpnManager.disconnect(explicitUserAction = true)
            return
        }

        val target = state.selectedServer ?: return
        if (target.id.startsWith("warp_") && !target.isConfigured) {
            provisionAndConnectWarp(autoConnect = true, onNeedVpnPermission = onNeedVpnPermission)
            return
        }

        if (!target.isConfigured) {
            val anyConfigured = state.servers.firstOrNull { it.isConfigured }
            if (anyConfigured != null && state.preferences.autoSelectFastest) {
                connectServerWithPermissionCheck(anyConfigured, onNeedVpnPermission)
            } else {
                onNeedConfig(target)
            }
            return
        }

        if (state.preferences.autoSelectFastest) {
            viewModelScope.launch {
                val best = pickFastestConfiguredServer() ?: target
                prefsRepo.setSelectedServerId(best.id)
                connectServerWithPermissionCheck(best, onNeedVpnPermission)
            }
        } else {
            connectServerWithPermissionCheck(target, onNeedVpnPermission)
        }
    }

    fun provisionAndConnectWarp(
        autoConnect: Boolean,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        if (provisioningWarp.value) return
        viewModelScope.launch {
            provisioningWarp.value = true
            statusBanner.value = "در حال اسکن پورت‌ها و دریافت خودکار سرورهای واقعی Cloudflare WARP…"
            val existingBase = prefsRepo.preferencesFlow.first().warpConfigText
            val poolResult = warpProvisioner.provisionMultiNodePool(
                context = getApplication(),
                speedTestManager = speedTestManager,
                existingBaseConfig = existingBase
            )
            provisioningWarp.value = false

            poolResult.onSuccess { nodes ->
                prefsRepo.saveWarpPool(nodes.map { it.id to it.configText })
                pingMetricsMap.update { current ->
                    val next = current.toMutableMap()
                    nodes.forEach { node ->
                        if (node.pingMs != null) {
                            val prev = next[node.id] ?: ServerTelemetryOverlay()
                            next[node.id] = prev.copy(pingMs = node.pingMs, isPinging = false, pingError = null)
                        }
                    }
                    next
                }

                val bestNode = nodes.filter { it.pingMs != null }.minByOrNull { it.pingMs!! } ?: nodes.first()
                prefsRepo.setSelectedServerId(bestNode.id)
                val info = WireGuardConfigOptimizer.extractEndpointInfo(bestNode.configText)
                val readyProfile = ServerProfile(
                    id = bestNode.id,
                    nameFa = bestNode.nameFa,
                    country = ServerCountry.CLOUDFLARE_AUTO,
                    cityFa = bestNode.cityFa,
                    wireGuardConfigText = bestNode.configText,
                    endpointHost = info.host,
                    endpointPort = info.port,
                    pingMs = bestNode.pingMs
                )
                statusBanner.value = "۴ سرور واقعی خودکار با فایل .conf روی دستگاه آماده و پینگ شد."
                if (autoConnect) {
                    connectServerWithPermissionCheck(readyProfile, onNeedVpnPermission)
                }
            }.onFailure { err ->
                statusBanner.value = "خطا در دریافت خودکار سرور واقعی: ${err.localizedMessage ?: "عدم دسترسی به اینترنت"}"
            }
        }
    }

    fun onVpnPermissionGranted() {
        val state = uiState.value
        val target = state.selectedServer ?: return
        if (target.isConfigured) {
            vpnManager.connect(
                server = target,
                optMode = state.preferences.optimizationMode,
                dnsPreset = state.preferences.dnsPreset
            )
        }
    }

    private fun connectServerWithPermissionCheck(
        server: ServerProfile,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        val prepareIntent = vpnManager.prepareVpnIntent()
        if (prepareIntent != null) {
            onNeedVpnPermission(prepareIntent)
            return
        }
        vpnManager.connect(
            server = server,
            optMode = uiState.value.preferences.optimizationMode,
            dnsPreset = uiState.value.preferences.dnsPreset
        )
    }

    fun pingAllConfiguredServers() {
        viewModelScope.launch {
            val configured = uiState.value.servers.filter { it.isConfigured }
            if (configured.isEmpty()) {
                provisionAndConnectWarp(autoConnect = false, onNeedVpnPermission = {})
                return@launch
            }
            configured.forEach { server ->
                launch { pingSingleServer(server) }
            }
        }
    }

    fun pingServer(server: ServerProfile) {
        viewModelScope.launch {
            pingSingleServer(server)
        }
    }

    suspend fun pingSingleServer(server: ServerProfile): Int? {
        val host = server.endpointHost
        if (!server.isConfigured || host.isNullOrBlank()) {
            pingMetricsMap.update { map ->
                map + (server.id to ServerTelemetryOverlay(pingError = "کانفیگ سرور موجود نیست"))
            }
            return null
        }

        pingMetricsMap.update { map ->
            val prev = map[server.id] ?: ServerTelemetryOverlay()
            map + (server.id to prev.copy(isPinging = true, pingError = null))
        }

        val result = speedTestManager.measurePing(host, server.endpointPort ?: 51820, samples = 4)
        pingMetricsMap.update { map ->
            val prev = map[server.id] ?: ServerTelemetryOverlay()
            map + (server.id to prev.copy(
                pingMs = result.avgMs,
                jitterMs = result.jitterMs,
                isPinging = false,
                pingError = result.error
            ))
        }
        return result.avgMs
    }

    private suspend fun pickFastestConfiguredServer(): ServerProfile? {
        val configured = uiState.value.servers.filter { it.isConfigured }
        if (configured.isEmpty()) return null
        if (configured.size == 1) return configured.first()

        val measured = coroutineScope {
            configured.map { server ->
                async { server to pingSingleServer(server) }
            }.awaitAll()
        }

        return measured
            .filter { it.second != null }
            .minByOrNull { it.second!! }
            ?.first
            ?: configured.first()
    }

    fun selectFastestServerNow() {
        viewModelScope.launch {
            val fastest = pickFastestConfiguredServer()
            if (fastest == null) {
                provisionAndConnectWarp(autoConnect = false, onNeedVpnPermission = {})
            } else {
                prefsRepo.setSelectedServerId(fastest.id)
                val pingSuffix = fastest.pingMs?.let { " (${it}ms)" } ?: ""
                statusBanner.value = "سریع‌ترین سرور انتخاب شد: ${fastest.nameFa}$pingSuffix"
            }
        }
    }

    fun startSpeedTest(server: ServerProfile?) {
        speedTestJob?.cancel()
        val isVpnUp = uiState.value.tunnelState == VpnTunnelState.CONNECTED
        val targetLabel = server?.nameFa ?: "خط اینترنت فعلی"
        val host = if (server?.isConfigured == true) server.endpointHost else null
        val port = if (server?.isConfigured == true) server.endpointPort else null

        speedTestJob = viewModelScope.launch {
            speedTestManager.runSpeedTest(
                targetServerId = server?.id,
                targetLabelFa = targetLabel,
                serverHost = host,
                serverPort = port,
                isVpnConnected = isVpnUp
            ).collect { result ->
                speedTestState.value = result
                if (result.stage == SpeedTestStage.COMPLETED && server != null) {
                    pingMetricsMap.update { map ->
                        val prev = map[server.id] ?: ServerTelemetryOverlay()
                        map + (server.id to prev.copy(
                            pingMs = result.pingMs ?: prev.pingMs,
                            jitterMs = result.jitterMs ?: prev.jitterMs,
                            downloadMbps = result.downloadMbps,
                            uploadMbps = result.uploadMbps
                        ))
                    }
                }
            }
        }
    }

    fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestState.value = SpeedTestState()
    }

    fun importWireGuardConfig(serverId: String, rawConfig: String, onResult: (Result<Unit>) -> Unit) {
        val validation = WireGuardConfigOptimizer.validateAndParse(rawConfig)
        if (validation.isFailure) {
            onResult(Result.failure(validation.exceptionOrNull() ?: IllegalArgumentException("کانفیگ نامعتبر است")))
            return
        }
        viewModelScope.launch {
            val targetId = if (serverId == "new_custom") {
                "custom_${System.currentTimeMillis()}"
            } else {
                serverId
            }
            val cleaned = rawConfig.trim()
            prefsRepo.saveServerConfig(targetId, cleaned)
            WarpProvisioner.saveConfigFile(getApplication(), targetId, cleaned)
            prefsRepo.setSelectedServerId(targetId)
            statusBanner.value = "کانفیگ WireGuard با موفقیت اعتبارسنجی و در فایل دستگاه ذخیره شد."
            onResult(Result.success(Unit))
        }
    }

    fun clearServerConfig(serverId: String) {
        viewModelScope.launch {
            prefsRepo.clearServerConfig(serverId)
            pingMetricsMap.update { it - serverId }
            statusBanner.value = "کانفیگ سرور پاک شد."
        }
    }

    fun setAutoSelectFastest(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSelectFastest(enabled) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoReconnect(enabled) }
    }

    fun setKillSwitchEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setKillSwitchEnabled(enabled) }
    }

    fun setOptimizationMode(mode: SpeedOptimizationMode) {
        viewModelScope.launch { prefsRepo.setOptimizationMode(mode) }
    }

    fun setDnsPreset(dnsPreset: DnsPreset) {
        viewModelScope.launch { prefsRepo.setDnsPreset(dnsPreset) }
    }

    fun setBatterySaverMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBatterySaverMode(enabled) }
    }

    fun testKillSwitchLockdown() {
        vpnManager.triggerKillSwitchVerificationDrop()
    }

    fun disableManualLockdown() {
        vpnManager.disconnect(explicitUserAction = true)
    }

    fun refreshDiagnostics() {
        batteryIgnored.value = vpnManager.isBatteryOptimizationIgnored()
        vpnManager.refreshSystemKillSwitchState()
    }

    fun dismissBanner() {
        statusBanner.value = null
    }

    fun onUiLifecycleChanged(isForeground: Boolean) {
        vpnManager.setUiForeground(isForeground)
    }

    override fun onCleared() {
        vpnManager.release()
        super.onCleared()
    }
}

private data class DiagnosticsBundle(
    val lastError: String?,
    val reconnectAttempt: Int,
    val batteryOk: Boolean,
    val banner: String?,
    val provisioning: Boolean
)

private data class ServerTelemetryOverlay(
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val isPinging: Boolean = false,
    val pingError: String? = null
)
