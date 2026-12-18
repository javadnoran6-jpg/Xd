package com.example.vpn

import com.example.model.SpeedTestStage
import com.example.model.SpeedTestState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class PingMeasurement(
    val avgMs: Int? = null,
    val jitterMs: Int? = null,
    val error: String? = null
)

class SpeedTestManager {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * Measures real network RTT and jitter to a configured server host/port.
     * Both TCP SYN-ACK and immediate TCP RST (ConnectException) measure true host RTT;
     * timeouts or DNS errors return an explicit failure without fabricating numbers.
     */
    suspend fun measurePing(host: String, port: Int, samples: Int = 4): PingMeasurement =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isBlank()) {
                return@withContext PingMeasurement(error = "آدرس سرور نامعتبر است")
            }
            val targetPort = if (port in 1..65535) port else 443
            val rtts = mutableListOf<Int>()

            for (i in 0 until samples) {
                if (!currentCoroutineContext().isActive) break
                val probePort = if (i % 2 == 1 && targetPort != 443) 443 else targetPort
                val startNs = System.nanoTime()
                val socket = Socket()
                try {
                    socket.connect(InetSocketAddress(cleanHost, probePort), 2200)
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                    rtts.add(elapsedMs)
                } catch (_: ConnectException) {
                    // Remote host actively replied with RST — valid network RTT measurement
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                    rtts.add(elapsedMs)
                } catch (_: Exception) {
                    // Sample timed out or unreachable
                } finally {
                    runCatching { socket.close() }
                }
            }

            if (rtts.isEmpty()) {
                PingMeasurement(error = "پاسخی از سرور دریافت نشد")
            } else {
                val avg = rtts.average().roundToInt()
                val jitter = if (rtts.size > 1) {
                    rtts.zipWithNext { a, b -> abs(a - b) }.average().roundToInt()
                } else {
                    0
                }
                PingMeasurement(avgMs = avg, jitterMs = jitter)
            }
        }

    fun runSpeedTest(
        targetServerId: String?,
        targetLabelFa: String,
        serverHost: String?,
        serverPort: Int?,
        isVpnConnected: Boolean
    ): Flow<SpeedTestState> = flow {
        var currentState = SpeedTestState(
            stage = SpeedTestStage.PINGING,
            targetServerId = targetServerId,
            targetLabelFa = targetLabelFa,
            progress = 0.05f,
            testedOverVpn = isVpnConnected
        )
        emit(currentState)

        // Step 1: Real Ping & Jitter
        val pingHost = serverHost?.takeIf { it.isNotBlank() } ?: "speed.cloudflare.com"
        val pingPort = if (serverHost.isNullOrBlank()) 443 else (serverPort ?: 443)
        val pingResult = measurePing(pingHost, pingPort, samples = 5)
        if (pingResult.avgMs == null) {
            emit(
                currentState.copy(
                    stage = SpeedTestStage.FAILED,
                    progress = 0f,
                    errorMessage = pingResult.error ?: "خطا در اندازه‌گیری پینگ سرور"
                )
            )
            return@flow
        }

        currentState = currentState.copy(
            stage = SpeedTestStage.DOWNLOADING,
            pingMs = pingResult.avgMs,
            jitterMs = pingResult.jitterMs,
            progress = 0.2f
        )
        emit(currentState)

        // Step 2: Real OkHttp Streaming Download Test (up to 15 MB or 4.5s)
        val downloadMbps = try {
            measureRealDownload { progressFraction, liveMbps ->
                currentState = currentState.copy(
                    stage = SpeedTestStage.DOWNLOADING,
                    progress = 0.2f + (progressFraction * 0.4f),
                    liveMbps = liveMbps
                )
                emit(currentState)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            emit(
                currentState.copy(
                    stage = SpeedTestStage.FAILED,
                    errorMessage = "خطا در تست دانلود: ${e.localizedMessage ?: "عدم دسترسی به اینترنت"}"
                )
            )
            return@flow
        }

        currentState = currentState.copy(
            stage = SpeedTestStage.UPLOADING,
            downloadMbps = downloadMbps,
            liveMbps = 0.0,
            progress = 0.6f
        )
        emit(currentState)

        // Step 3: Real OkHttp Streaming Upload Test (up to 5 MB or 4.5s)
        val uploadMbps = try {
            measureRealUpload { progressFraction, liveMbps ->
                currentState = currentState.copy(
                    stage = SpeedTestStage.UPLOADING,
                    progress = 0.6f + (progressFraction * 0.4f),
                    liveMbps = liveMbps
                )
                emit(currentState)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            emit(
                currentState.copy(
                    stage = SpeedTestStage.FAILED,
                    errorMessage = "خطا در تست آپلود: ${e.localizedMessage ?: "عدم دسترسی به اینترنت"}"
                )
            )
            return@flow
        }

        emit(
            currentState.copy(
                stage = SpeedTestStage.COMPLETED,
                progress = 1f,
                uploadMbps = uploadMbps,
                liveMbps = 0.0,
                errorMessage = null
            )
        )
    }.flowOn(Dispatchers.IO)

    private suspend fun measureRealDownload(
        onProgress: suspend (fraction: Float, liveMbps: Double) -> Unit
    ): Double {
        val targetBytes = 15_000_000L
        val maxDurationNs = 4_500_000_000L
        val request = Request.Builder()
            .url("https://speed.cloudflare.com/__down?bytes=$targetBytes")
            .header("Cache-Control", "no-store")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val source = body.source()
            val buffer = ByteArray(32 * 1024)
            var totalBytes = 0L
            val startNs = System.nanoTime()
            var lastEmitNs = startNs

            while (currentCoroutineContext().isActive) {
                val read = source.read(buffer)
                if (read == -1) break
                totalBytes += read
                val nowNs = System.nanoTime()
                val elapsedNs = nowNs - startNs

                if (nowNs - lastEmitNs >= 180_000_000L && elapsedNs > 0) {
                    val liveMbps = (totalBytes * 8.0) / (elapsedNs / 1_000_000_000.0) / 1_000_000.0
                    val timeFraction = (elapsedNs.toFloat() / maxDurationNs.toFloat()).coerceIn(0f, 1f)
                    val byteFraction = (totalBytes.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                    onProgress(maxOf(timeFraction, byteFraction), liveMbps)
                    lastEmitNs = nowNs
                }

                if (elapsedNs >= maxDurationNs) break
            }

            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            return (totalBytes * 8.0) / totalSec / 1_000_000.0
        }
    }

    private suspend fun measureRealUpload(
        onProgress: suspend (fraction: Float, liveMbps: Double) -> Unit
    ): Double {
        val totalUploadBytes = 4_000_000L
        val chunk = ByteArray(32 * 1024) { 0x5A }
        var bytesSent = 0L
        val startNs = System.nanoTime()

        val requestBody = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength(): Long = totalUploadBytes

            override fun writeTo(sink: BufferedSink) {
                var remaining = totalUploadBytes
                while (remaining > 0) {
                    val toWrite = minOf(chunk.size.toLong(), remaining).toInt()
                    sink.write(chunk, 0, toWrite)
                    sink.flush()
                    bytesSent += toWrite
                    remaining -= toWrite
                    val elapsedNs = System.nanoTime() - startNs
                    if (elapsedNs > 4_500_000_000L) break
                }
            }
        }

        val request = Request.Builder()
            .url("https://speed.cloudflare.com/__up")
            .post(requestBody)
            .build()

        onProgress(0.25f, 0.0)
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
        }
        val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
        val finalMbps = (bytesSent * 8.0) / totalSec / 1_000_000.0
        onProgress(1f, finalMbps)
        return finalMbps
    }
}
