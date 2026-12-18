package com.example.vpn

import android.content.Context
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

data class WarpNodeSpec(
    val id: String,
    val nameFa: String,
    val cityFa: String,
    val port: Int,
    val configText: String,
    val pingMs: Int? = null
)

class WarpProvisioner {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Generates a fresh Curve25519 WireGuard keypair on-device and registers it
     * with Cloudflare's public WARP registration API to obtain a real, working
     * WireGuard peer configuration without hardcoding any keys in source code.
     */
    suspend fun registerNewWarpConfig(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val keyPair = KeyPair()
            val privateKeyB64 = keyPair.privateKey.toBase64()
            val publicKeyB64 = keyPair.publicKey.toBase64()

            val installId = UUID.randomUUID().toString().replace("-", "").take(22)
            val fcmToken = "$installId:APA91b" + UUID.randomUUID().toString().replace("-", "")
            val tos = Instant.now().toString()

            val payload = """
                {
                  "key": "$publicKeyB64",
                  "install_id": "$installId",
                  "fcm_token": "$fcmToken",
                  "tos": "$tos",
                  "model": "Android",
                  "serial_number": "$installId",
                  "locale": "en_US"
                }
            """.trimIndent()

            val request = Request.Builder()
                .url("https://api.cloudflareclient.com/v0a2158/reg")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .header("CF-Client-Version", "a-6.10-2158")
                .header("User-Agent", "okhttp/3.12.1")
                .build()

            val responseBody = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("خطای سرور Cloudflare WARP: کد ${response.code}")
                }
                response.body?.string() ?: throw IOException("پاسخ خالی از سرور WARP دریافت شد")
            }

            val conf = buildWireGuardConfigFromResponse(responseBody, privateKeyB64)
            WireGuardConfigOptimizer.validateAndParse(conf).getOrThrow()
            conf
        }
    }

    /**
     * Probes real Cloudflare WARP Anycast IP candidates in parallel on the current carrier
     * (Rightel, Irancell, MCI, Wi-Fi) and returns reachable IPs ordered by lowest RTT.
     */
    suspend fun findFastestEndpoints(
        speedTestManager: SpeedTestManager,
        candidates: List<String> = CARRIER_ANYCAST_IPS
    ): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
        coroutineScope {
            candidates.map { ip ->
                async {
                    val res = speedTestManager.measurePing(ip, port = 443, samples = 2)
                    val avg = res.avgMs
                    if (avg != null) ip to avg else null
                }
            }.awaitAll()
                .filterNotNull()
                .sortedBy { it.second }
        }
    }

    /**
     * Provisions a real multi-node WireGuard pool backed by an authentic Cloudflare WARP
     * registration, probes the best carrier endpoints, creates 4 distinct .conf profiles
     * across diverse Anycast IPs & UDP ports (2408, 500, 4500, 1701), and saves each
     * .conf file into app-private storage.
     */
    suspend fun provisionMultiNodePool(
        context: Context,
        speedTestManager: SpeedTestManager,
        existingBaseConfig: String? = null
    ): Result<List<WarpNodeSpec>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseConfig = existingBaseConfig
                ?.takeIf { it.isNotBlank() && WireGuardConfigOptimizer.validateAndParse(it).isSuccess }
                ?: registerNewWarpConfig().getOrThrow()

            val probed = findFastestEndpoints(speedTestManager)
            val rankedHosts: List<Pair<String, Int?>> = if (probed.isNotEmpty()) {
                probed.map { it.first to it.second }
            } else {
                DEFAULT_FALLBACK_IPS.map { it to null }
            }

            val nodes = buildCarrierPoolFromBaseConfig(baseConfig, rankedHosts)
            nodes.forEach { node ->
                WireGuardConfigOptimizer.validateAndParse(node.configText).getOrThrow()
                saveConfigFile(context, node.id, node.configText)
            }
            nodes
        }
    }

    companion object {
        val CARRIER_ANYCAST_IPS: List<String> = listOf(
            "162.159.192.1",
            "162.159.192.10",
            "162.159.193.5",
            "162.159.193.10",
            "162.159.195.1",
            "162.159.195.15",
            "188.114.96.1",
            "188.114.96.8",
            "188.114.97.2",
            "188.114.98.5",
            "188.114.99.2",
            "188.114.99.10"
        )

        val DEFAULT_FALLBACK_IPS: List<String> = listOf(
            "162.159.192.1",
            "162.159.193.10",
            "188.114.96.1",
            "188.114.99.2"
        )

        private val CARRIER_SLOT_META = listOf(
            Triple("warp_auto", "خودکار ۱ — سریع‌ترین مسیر (پورت 2408)", 2408) to "بهینه همه اپراتورها و اینستاگرام",
            Triple("warp_edge_2", "خودکار ۲ — بهینه رایتل و ایرانسل (پورت 500)", 500) to "لبه Cloudflare • عبور پایدار موبایل",
            Triple("warp_edge_3", "خودکار ۳ — همراه اول و وای‌فای (پورت 4500)", 4500) to "لبه Cloudflare • ضد تأخیر NAT",
            Triple("warp_edge_4", "خودکار ۴ — پشتیبان خودکار (پورت 1701)", 1701) to "لبه Cloudflare • سوئیچ خودکار Failover"
        )

        fun saveConfigFile(context: Context, serverId: String, configText: String): File {
            val dir = File(context.filesDir, "configs").apply { mkdirs() }
            val safeName = serverId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "$safeName.conf")
            file.writeText(configText.trim() + "\n", Charsets.UTF_8)
            return file
        }

        fun rewriteEndpoint(configText: String, endpointHostPort: String): String {
            val lines = configText.lines()
            var replacedEndpoint = false
            val out = mutableListOf<String>()
            for (raw in lines) {
                val trimmed = raw.trim()
                when {
                    trimmed.startsWith("Endpoint", ignoreCase = true) && trimmed.contains("=") -> {
                        out.add("Endpoint = $endpointHostPort")
                        replacedEndpoint = true
                    }
                    trimmed.startsWith("PersistentKeepalive", ignoreCase = true) && trimmed.contains("=") -> {
                        out.add("PersistentKeepalive = 15")
                    }
                    else -> out.add(raw)
                }
            }
            if (!replacedEndpoint) {
                out.add("Endpoint = $endpointHostPort")
            }
            return out.joinToString("\n").trim()
        }

        fun buildCarrierPoolFromBaseConfig(
            baseConfigText: String,
            rankedHosts: List<Pair<String, Int?>>
        ): List<WarpNodeSpec> {
            val hosts = rankedHosts.ifEmpty { DEFAULT_FALLBACK_IPS.map { it to null } }
            return CARRIER_SLOT_META.mapIndexed { index, (triple, cityFa) ->
                val (id, nameFa, port) = triple
                val (host, pingMs) = hosts[index % hosts.size]
                val rewritten = rewriteEndpoint(baseConfigText, "$host:$port")
                WarpNodeSpec(
                    id = id,
                    nameFa = nameFa,
                    cityFa = cityFa,
                    port = port,
                    configText = rewritten,
                    pingMs = pingMs
                )
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun buildWireGuardConfigFromResponse(jsonText: String, privateKeyB64: String): String {
            val root = SimpleJson.parseObject(jsonText)
            val config = root["config"] as? Map<String, Any?>
                ?: throw IllegalArgumentException("فیلد config در پاسخ WARP یافت نشد.")

            val iface = config["interface"] as? Map<String, Any?>
                ?: throw IllegalArgumentException("فیلد interface در پاسخ WARP یافت نشد.")
            val addresses = iface["addresses"] as? Map<String, Any?>
                ?: throw IllegalArgumentException("فیلد addresses در پاسخ WARP یافت نشد.")

            val ipv4 = (addresses["v4"] as? String).orEmpty().trim()
            val ipv6 = (addresses["v6"] as? String).orEmpty().trim()
            require(ipv4.isNotBlank()) { "آدرس IPv4 از سرور WARP دریافت نشد." }

            val peers = config["peers"] as? List<Any?>
                ?: throw IllegalArgumentException("لیست peers در پاسخ WARP یافت نشد.")
            val peer = peers.firstOrNull() as? Map<String, Any?>
                ?: throw IllegalArgumentException("اطلاعات Peer از سرور WARP دریافت نشد.")

            val peerPublicKey = (peer["public_key"] as? String).orEmpty().trim()
            require(peerPublicKey.isNotBlank()) { "کلید عمومی سرور WARP یافت نشد." }

            val endpointObj = peer["endpoint"] as? Map<String, Any?> ?: emptyMap()
            val rawV4Endpoint = (endpointObj["v4"] as? String).orEmpty().trim()
            val rawHostEndpoint = (endpointObj["host"] as? String).orEmpty().trim()

            val endpoint = when {
                rawV4Endpoint.contains(":") && !rawV4Endpoint.endsWith(":0") -> rawV4Endpoint
                rawHostEndpoint.contains(":") && !rawHostEndpoint.endsWith(":0") -> rawHostEndpoint
                rawHostEndpoint.isNotBlank() -> "$rawHostEndpoint:2408"
                else -> "engage.cloudflareclient.com:2408"
            }

            val addressLine = if (ipv6.isNotBlank()) "$ipv4/32, $ipv6/128" else "$ipv4/32"

            return buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = $privateKeyB64")
                appendLine("Address = $addressLine")
                appendLine("DNS = 1.1.1.1, 1.0.0.1")
                appendLine("MTU = 1280")
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = $peerPublicKey")
                appendLine("Endpoint = $endpoint")
                appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
                appendLine("PersistentKeepalive = 15")
            }.trim()
        }
    }
}

private class SimpleJson(private val src: String) {
    private var pos = 0

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun parseObject(json: String): Map<String, Any?> {
            val parser = SimpleJson(json)
            val value = parser.parseValue()
            return value as? Map<String, Any?>
                ?: throw IllegalArgumentException("Expected JSON object")
        }
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (val c = src[pos]) {
            '{' -> parseObjectInternal()
            '[' -> parseArrayInternal()
            '"' -> parseString()
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected char '$c' at $pos")
        }
    }

    private fun parseObjectInternal(): Map<String, Any?> {
        pos++ // '{'
        val map = linkedMapOf<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (pos < src.length) {
            skipWs()
            val key = parseString()
            skipWs()
            if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected ':'")
            pos++
            val value = parseValue()
            map[key] = value
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            } else {
                throw IllegalArgumentException("Malformed JSON object at $pos")
            }
        }
        return map
    }

    private fun parseArrayInternal(): List<Any?> {
        pos++ // '['
        val list = mutableListOf<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (pos < src.length) {
            list.add(parseValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            } else {
                throw IllegalArgumentException("Malformed JSON array at $pos")
            }
        }
        return list
    }

    private fun parseString(): String {
        if (src[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
        pos++
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) break
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun parseBoolean(): Boolean {
        return if (src.startsWith("true", pos)) {
            pos += 4; true
        } else if (src.startsWith("false", pos)) {
            pos += 5; false
        } else {
            throw IllegalArgumentException("Invalid boolean at $pos")
        }
    }

    private fun parseNull(): Any? {
        if (src.startsWith("null", pos)) {
            pos += 4
            return null
        }
        throw IllegalArgumentException("Invalid null at $pos")
    }

    private fun parseNumber(): Number {
        val start = pos
        while (pos < src.length && src[pos] in "0123456789.-+eE") pos++
        val raw = src.substring(start, pos)
        return raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: 0
    }
}
