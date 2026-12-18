package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.NetworkPing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ServerProfile
import com.example.model.SpeedTestStage
import com.example.model.VpnTunnelState
import com.example.ui.PariaUiState
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepPlum
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SecureEmerald
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedTestScreen(
    state: PariaUiState,
    onStartSpeedTest: (ServerProfile?) -> Unit,
    onCancelSpeedTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val speedState = state.speedTestState
    var selectedTargetId by remember(state.selectedServerId) {
        mutableStateOf<String?>(state.selectedServerId)
    }

    val selectedTargetServer = state.servers.firstOrNull { it.id == selectedTargetId }
    val isRunning = speedState.stage == SpeedTestStage.PINGING ||
        speedState.stage == SpeedTestStage.DOWNLOADING ||
        speedState.stage == SpeedTestStage.UPLOADING

    val displayedMbps = when (speedState.stage) {
        SpeedTestStage.DOWNLOADING, SpeedTestStage.UPLOADING -> speedState.liveMbps
        SpeedTestStage.COMPLETED -> speedState.downloadMbps ?: 0.0
        else -> 0.0
    }
    val gaugeRatio by animateFloatAsState(
        targetValue = (displayedMbps / 150.0).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(250),
        label = "speedGauge"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "تست سرعت واقعی (Speed Test)",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (state.tunnelState == VpnTunnelState.CONNECTED) {
                        "اندازه‌گیری سرعت واقعی از داخل تونل VPN متصل"
                    } else {
                        "اندازه‌گیری پینگ، دانلود و آپلود واقعی پیش از اتصال"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            // Target Server Selector Chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.servers.take(3).forEach { server ->
                    FilterChip(
                        selected = selectedTargetId == server.id,
                        onClick = { if (!isRunning) selectedTargetId = server.id },
                        label = { Text(server.country.titleFa) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("speedtest_target_${server.id}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepPlum,
                            selectedLabelColor = TextPrimary,
                            containerColor = SurfaceCard,
                            labelColor = TextSecondary
                        )
                    )
                }
                FilterChip(
                    selected = selectedTargetId == null,
                    onClick = { if (!isRunning) selectedTargetId = null },
                    label = { Text("خط فعلی") },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("speedtest_target_direct"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DeepPlum,
                        selectedLabelColor = TextPrimary,
                        containerColor = SurfaceCard,
                        labelColor = TextSecondary
                    )
                )
            }

            if (selectedTargetServer != null && !selectedTargetServer.isConfigured) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AmberPulse.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.6f)),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "توجه: برای ${selectedTargetServer.nameFa} هنوز کانفیگ سروری وارد نشده است؛ بنابراین پینگ و سرعت روی مسیر پایه اینترنت شما سنجیده می‌شود.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberPulse,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Speedometer Arc Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(210.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 16.dp.toPx()
                            val inset = strokeW / 2f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            drawArc(
                                color = SurfaceStroke,
                                startAngle = 140f,
                                sweepAngle = 260f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(ElectricPurple, NeonViolet, SecureEmerald)
                                ),
                                startAngle = 140f,
                                sweepAngle = 260f * gaugeRatio,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format("%.1f", displayedMbps),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                            Text(
                                text = "Mbps",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = NeonViolet
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when (speedState.stage) {
                                    SpeedTestStage.IDLE -> "آماده تست"
                                    SpeedTestStage.PINGING -> "در حال سنجش پینگ…"
                                    SpeedTestStage.DOWNLOADING -> "در حال تست دانلود…"
                                    SpeedTestStage.UPLOADING -> "در حال تست آپلود…"
                                    SpeedTestStage.COMPLETED -> if (speedState.testedOverVpn) "تکمیل (روی VPN)" else "تکمیل (پیش از اتصال)"
                                    SpeedTestStage.FAILED -> "تست ناموفق"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    if (isRunning) {
                        LinearProgressIndicator(
                            progress = { speedState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = NeonViolet,
                            trackColor = SurfaceCard
                        )
                    }

                    if (!speedState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = speedState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrimsonAlert
                        )
                    }

                    if (isRunning) {
                        OutlinedButton(
                            onClick = onCancelSpeedTest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_speedtest_button"),
                            border = BorderStroke(1.dp, CrimsonAlert),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("توقف تست")
                        }
                    } else {
                        Button(
                            onClick = { onStartSpeedTest(selectedTargetServer) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_speedtest_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("شروع تست سرعت واقعی")
                        }
                    }
                }
            }

            // Result Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpeedResultCard(
                    title = "پینگ و جیتر",
                    value = speedState.pingMs?.let { "$it ms" } ?: "--",
                    sub = speedState.jitterMs?.let { "جیتر: $it ms" } ?: "TCP RTT",
                    icon = Icons.Outlined.NetworkPing,
                    accent = LavenderGlow,
                    modifier = Modifier.weight(1f)
                )
                SpeedResultCard(
                    title = "دانلود",
                    value = speedState.downloadMbps?.let { String.format("%.1f", it) } ?: "--",
                    sub = "Mbps",
                    icon = Icons.Outlined.ArrowDownward,
                    accent = SecureEmerald,
                    modifier = Modifier.weight(1f)
                )
                SpeedResultCard(
                    title = "آپلود",
                    value = speedState.uploadMbps?.let { String.format("%.1f", it) } ?: "--",
                    sub = "Mbps",
                    icon = Icons.Outlined.ArrowUpward,
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SpeedResultCard(
    title: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, SurfaceStroke),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
            Text(sub, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}
