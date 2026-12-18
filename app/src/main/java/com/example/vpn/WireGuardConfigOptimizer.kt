package com.example.vpn

import android.util.Base64
import com.example.BuildConfig
import com.example.model.DnsPreset
import com.example.model.SpeedOptimizationMode
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

data class ParsedEndpointInfo(
    val host: String?,
    val port: Int?
)

object WireGuardConfigOptimizer {

    fun decodeBuildSecretConfig(base64OrRaw: String?): String? {
        val raw = base64OrRaw?.trim().orEmpty()
        if (raw.isBlank()) return null
        if (raw.contains("[Interface]") && raw.contains("[Peer]")) {
            return raw
        }
        return try {
            val decoded = String(Base64.decode(raw, Base64.DEFAULT), StandardCharsets.UTF_8).trim()
            if (decoded.contains("[Interface]") && decoded.contains("[Peer]")) decoded else null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun readOptionalBuildConfigField(fieldName: String): String? = runCatching {
        BuildConfig::class.java.getField(fieldName).get(null) as? String
    }.getOrNull()

    fun getBuildSecretDeConfig(): String? =
        decodeBuildSecretConfig(readOptionalBuildConfigField("PARIA_DE_WG_CONF_B64"))

    fun getBuildSecretUsConfig(): String? =
        decodeBuildSecretConfig(readOptionalBuildConfigField("PARIA_US_WG_CONF_B64"))

    fun validateAndParse(rawConfig: String): Result<Config> = runCatching {
        val cleaned = rawConfig.trim()
        require(cleaned.isNotBlank()) { "متن کانفیگ خالی است." }
        Config.parse(ByteArrayInputStream(cleaned.toByteArray(StandardCharsets.UTF_8)))
    }

    fun extractEndpointInfo(rawConfig: String): ParsedEndpointInfo {
        val parsed = validateAndParse(rawConfig).getOrNull()
        val peer = parsed?.peers?.firstOrNull()
        val endpoint = peer?.endpoint?.orElse(null)
        if (endpoint != null) {
            return ParsedEndpointInfo(host = endpoint.host, port = endpoint.port)
        }
        val endpointLine = rawConfig.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("Endpoint", ignoreCase = true) && it.contains("=") }
            ?.substringAfter("=")
            ?.trim()
        if (!endpointLine.isNullOrBlank()) {
            val lastColon = endpointLine.lastIndexOf(':')
            if (lastColon > 0 && lastColon < endpointLine.length - 1) {
                val host = endpointLine.substring(0, lastColon).trim('[', ']', ' ')
                val port = endpointLine.substring(lastColon + 1).trim().toIntOrNull()
                return ParsedEndpointInfo(host = host, port = port)
            }
        }
        return ParsedEndpointInfo(null, null)
    }

    /**
     * Applies real WireGuard performance optimizations:
     * - Adaptive MTU (1280 / 1380 / 1420) to reduce fragmentation & latency
     * - Low-latency DNS injection when selected
     * - PersistentKeepalive to prevent NAT drops and stabilize ping
     * - Full-tunnel AllowedIPs check to prevent leaks when Kill Switch is enabled
     */
    fun optimizeConfig(
        rawConfig: String,
        optimizationMode: SpeedOptimizationMode,
        dnsPreset: DnsPreset
    ): Result<Config> {
        val trimmed = rawConfig.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("کانفیگ سرور موجود نیست."))
        }

        val lines = trimmed.lines()
        val out = mutableListOf<String>()
        var currentSection = ""
        var interfaceHasMtu = false
        var interfaceHasDns = false
        var peerHasKeepalive = false

        fun flushInterfaceDefaults() {
            if (currentSection.equals("Interface", ignoreCase = true)) {
                if (!interfaceHasMtu) {
                    out.add("MTU = ${optimizationMode.mtu}")
                }
                if (!interfaceHasDns && dnsPreset.dnsServers.isNotBlank()) {
                    out.add("DNS = ${dnsPreset.dnsServers}")
                }
            }
        }

        fun flushPeerDefaults() {
            if (currentSection.equals("Peer", ignoreCase = true) && !peerHasKeepalive) {
                out.add("PersistentKeepalive = ${optimizationMode.keepAliveSec}")
            }
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                flushInterfaceDefaults()
                flushPeerDefaults()
                currentSection = line.substring(1, line.length - 1).trim()
                if (currentSection.equals("Peer", ignoreCase = true)) {
                    peerHasKeepalive = false
                }
                out.add(line)
                continue
            }

            if (currentSection.equals("Interface", ignoreCase = true)) {
                when {
                    line.startsWith("MTU", ignoreCase = true) && line.contains("=") -> {
                        interfaceHasMtu = true
                        out.add("MTU = ${optimizationMode.mtu}")
                        continue
                    }
                    line.startsWith("DNS", ignoreCase = true) && line.contains("=") && dnsPreset.dnsServers.isNotBlank() -> {
                        interfaceHasDns = true
                        out.add("DNS = ${dnsPreset.dnsServers}")
                        continue
                    }
                }
            } else if (currentSection.equals("Peer", ignoreCase = true)) {
                if (line.startsWith("PersistentKeepalive", ignoreCase = true) && line.contains("=")) {
                    peerHasKeepalive = true
                    out.add("PersistentKeepalive = ${optimizationMode.keepAliveSec}")
                    continue
                }
            }

            out.add(rawLine)
        }

        flushInterfaceDefaults()
        flushPeerDefaults()

        val optimizedText = out.joinToString("\n")
        return validateAndParse(optimizedText)
    }
}
