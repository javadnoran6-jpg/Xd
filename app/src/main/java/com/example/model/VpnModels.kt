package com.example.model

enum class ServerCountry(val titleFa: String, val code: String) {
    CLOUDFLARE_AUTO("خودکار جهانی", "AUTO"),
    GERMANY("آلمان", "DE"),
    USA("آمریکا", "US"),
    CUSTOM("سفارشی", "CUSTOM")
}

enum class VpnTunnelState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    KILL_SWITCH_LOCKED,
    ERROR
}

enum class DnsPreset(val labelFa: String, val dnsServers: String) {
    CLOUDFLARE("Cloudflare (1.1.1.1) - کمترین پینگ", "1.1.1.1, 1.0.0.1"),
    QUAD9("Quad9 (9.9.9.9) - امنیت بالا", "9.9.9.9, 149.112.112.112"),
    GOOGLE("Google (8.8.8.8) - پایدار", "8.8.8.8, 8.8.4.4"),
    CONFIG_DEFAULT("DNS پیش‌فرض کانفیگ", "")
}

enum class SpeedOptimizationMode(val labelFa: String, val mtu: Int, val keepAliveSec: Int) {
    MAX_SPEED("حداکثر سرعت (MTU 1420)", 1420, 25),
    BALANCED("متعادل و پایدار (MTU 1380)", 1380, 25),
    LOW_PING_MOBILE("کاهش پینگ و ضد قطعی (MTU 1280)", 1280, 15)
}

data class ServerProfile(
    val id: String,
    val nameFa: String,
    val country: ServerCountry,
    val cityFa: String,
    val wireGuardConfigText: String? = null,
    val endpointHost: String? = null,
    val endpointPort: Int? = null,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val lastDownloadMbps: Double? = null,
    val lastUploadMbps: Double? = null,
    val isPinging: Boolean = false,
    val pingError: String? = null,
    val isFromSecret: Boolean = false
) {
    val isConfigured: Boolean
        get() = !wireGuardConfigText.isNullOrBlank()
}

data class TrafficStats(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val totalRxBytes: Long = 0L,
    val totalTxBytes: Long = 0L,
    val activePingMs: Int? = null,
    val connectedDurationSec: Long = 0L
)

enum class SpeedTestStage {
    IDLE,
    PINGING,
    DOWNLOADING,
    UPLOADING,
    COMPLETED,
    FAILED
}

data class SpeedTestState(
    val stage: SpeedTestStage = SpeedTestStage.IDLE,
    val targetServerId: String? = null,
    val targetLabelFa: String = "",
    val progress: Float = 0f,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val liveMbps: Double = 0.0,
    val errorMessage: String? = null,
    val testedOverVpn: Boolean = false
)

data class KillSwitchStatus(
    val appKillSwitchEnabled: Boolean = true,
    val isLockdownActive: Boolean = false,
    val systemAlwaysOnVpn: Boolean = false,
    val systemLockdownEnabled: Boolean = false,
    val lastTriggeredReason: String? = null
)

data class PariaPreferences(
    val selectedServerId: String = "warp_auto",
    val autoSelectFastest: Boolean = true,
    val autoReconnect: Boolean = true,
    val killSwitchEnabled: Boolean = true,
    val optimizationMode: SpeedOptimizationMode = SpeedOptimizationMode.LOW_PING_MOBILE,
    val dnsPreset: DnsPreset = DnsPreset.CLOUDFLARE,
    val batterySaverMode: Boolean = true,
    val warpConfigText: String? = null,
    val warpPoolConfigsJson: String = "",
    val deConfigText: String? = null,
    val usConfigText: String? = null,
    val customServersJson: String = ""
)
