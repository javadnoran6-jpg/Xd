package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.model.ServerProfile
import com.example.model.VpnTunnelState
import com.example.ui.PariaUiState
import com.example.ui.components.CircularCountryFlag
import com.example.ui.components.PariaCrownLogo
import com.example.ui.components.SignalStrengthBars
import com.example.ui.components.WorldMapShieldHero
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepPlum
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SecureEmerald
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceHighlight
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    state: PariaUiState,
    onPowerClick: () -> Unit,
    onSelectServer: (String) -> Unit,
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onConfigureServer: (ServerProfile) -> Unit,
    onProvisionWarp: () -> Unit,
    onDisableLockdown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeAccent by animateColorAsState(
        targetValue = when (state.tunnelState) {
            VpnTunnelState.CONNECTED -> SecureEmerald
            VpnTunnelState.CONNECTING, VpnTunnelState.RECONNECTING -> AmberPulse
            VpnTunnelState.KILL_SWITCH_LOCKED, VpnTunnelState.ERROR -> CrimsonAlert
            VpnTunnelState.DISCONNECTED -> NeonViolet
        },
        label = "accentAnim"
    )

    val deServer = state.servers.firstOrNull { it.id == "de_primary" }
    val usServer = state.servers.firstOrNull { it.id == "us_primary" }
    val warpServer = state.servers.firstOrNull { it.id == "warp_auto" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF09051F), ObsidianBg, Color(0xFF08041A))
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar matching mockup: Menu | Crown + Paria VPN | Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("top_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "تنظیمات امنیت و Kill Switch",
                        tint = TextPrimary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PariaCrownLogo()
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) {
                                append("Paria ")
                            }
                            withStyle(SpanStyle(color = NeonViolet, fontWeight = FontWeight.ExtraBold)) {
                                append("VPN")
                            }
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = SecureEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "آزادانه و امن در اینترنت بگردید…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onOpenServers,
                    modifier = Modifier.testTag("top_servers_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "لیست سرورها",
                        tint = TextPrimary
                    )
                }
            }

            // Kill Switch Lockdown Alert Banner
            if (state.tunnelState == VpnTunnelState.KILL_SWITCH_LOCKED || state.killSwitchStatus.isLockdownActive) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.16f)),
                    border = BorderStroke(1.dp, CrimsonAlert),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "قفل امنیتی Kill Switch فعال شد — دسترسی آزاد اینترنت مسدود است",
                            style = MaterialTheme.typography.labelLarge,
                            color = CrimsonAlert
                        )
                        Button(
                            onClick = onDisableLockdown,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("unlock_kill_switch_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                        ) {
                            Text("قطع کامل و آزادسازی شبکه")
                        }
                    }
                }
            }

            // World Map + Shield Lock Centerpiece
            WorldMapShieldHero(tunnelState = state.tunnelState)

            // Side-by-side Germany & USA Quick Selector Cards (matching mockup)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (deServer != null) {
                    CountryQuickCard(
                        server = deServer,
                        englishSubtitle = "Germany",
                        isSelected = state.selectedServerId == deServer.id,
                        onClick = {
                            if (deServer.isConfigured) onSelectServer(deServer.id)
                            else onConfigureServer(deServer)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (usServer != null) {
                    CountryQuickCard(
                        server = usServer,
                        englishSubtitle = "United States",
                        isSelected = state.selectedServerId == usServer.id,
                        onClick = {
                            if (usServer.isConfigured) onSelectServer(usServer.id)
                            else onConfigureServer(usServer)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Quick real Cloudflare WARP 1-Tap pill showing multi-node carrier status
            val warpNodes = state.servers.filter { it.id.startsWith("warp_") }
            val readyWarpCount = warpNodes.count { it.isConfigured }
            val activeWarp = warpNodes.firstOrNull { it.id == state.selectedServerId }
                ?: warpServer
            if (activeWarp != null) {
                val warpSelected = state.selectedServerId.startsWith("warp_")
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (activeWarp.isConfigured) onSelectServer(activeWarp.id)
                            else onProvisionWarp()
                        }
                        .testTag("warp_quick_pill"),
                    color = if (warpSelected) DeepPlum.copy(alpha = 0.55f) else SurfaceCard,
                    border = BorderStroke(
                        1.dp,
                        if (warpSelected) NeonViolet else SurfaceStroke
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = AmberPulse,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (readyWarpCount > 0) {
                                    val portSuffix = activeWarp.endpointPort?.let { ":$it" } ?: ""
                                    val pingSuffix = activeWarp.pingMs?.let { " • ${it}ms" } ?: ""
                                    "$readyWarpCount سرور خودکار آماده (${activeWarp.endpointHost ?: "WARP"}$portSuffix$pingSuffix)"
                                } else {
                                    "در حال آماده‌سازی خودکار سرورهای واقعی سیم‌کارت…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (warpSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "انتخاب‌شده",
                                tint = SecureEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Glowing Power Button Orb
            VpnPowerOrb(
                tunnelState = state.tunnelState,
                isProvisioning = state.isProvisioningServer,
                accentColor = activeAccent,
                onClick = onPowerClick
            )

            // Status Title & Hint
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = when {
                        state.isProvisioningServer -> "در حال ثبت‌نام واقعی در سرور WARP…"
                        state.tunnelState == VpnTunnelState.DISCONNECTED -> "اتصال به VPN"
                        state.tunnelState == VpnTunnelState.CONNECTING -> "در حال برقراری تونل امن…"
                        state.tunnelState == VpnTunnelState.CONNECTED -> "متصل و ایمن"
                        state.tunnelState == VpnTunnelState.RECONNECTING -> "اتصال مجدد خودکار (${state.reconnectAttempt})…"
                        state.tunnelState == VpnTunnelState.KILL_SWITCH_LOCKED -> "قفل Kill Switch فعال است"
                        else -> "خطا در برقراری اتصال"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state.tunnelState == VpnTunnelState.CONNECTED) SecureEmerald else TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        state.tunnelState == VpnTunnelState.CONNECTED -> {
                            val name = state.selectedServer?.nameFa ?: "WireGuard"
                            "$name • زمان: ${formatDuration(state.trafficStats.connectedDurationSec)}"
                        }
                        !state.lastError.isNullOrBlank() -> state.lastError
                        else -> "برای اتصال روی دکمه بزنید"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (!state.lastError.isNullOrBlank()) CrimsonAlert else TextSecondary
                )
            }

            // Bottom Download / Upload Speed Pill (matching mockup)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.92f)),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpeedPillColumn(
                        title = "دانلود",
                        rateText = formatSpeedRate(state.trafficStats.downloadBytesPerSec),
                        icon = Icons.Outlined.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(SurfaceStroke)
                    )
                    SpeedPillColumn(
                        title = "آپلود",
                        rateText = formatSpeedRate(state.trafficStats.uploadBytesPerSec),
                        icon = Icons.Outlined.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CountryQuickCard(
    server: ServerProfile,
    englishSubtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .testTag("quick_country_${server.id}"),
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected) Color(0xFF1F114C) else SurfaceCard
            ),
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) NeonViolet else SurfaceStroke
            ),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularCountryFlag(country = server.country, size = 34.dp)
                    Column {
                        Text(
                            text = server.country.titleFa,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = englishSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SignalStrengthBars(pingMs = server.pingMs, isConfigured = server.isConfigured)
                    Text(
                        text = when {
                            !server.isConfigured -> "وارد کردن کانفیگ"
                            server.pingMs != null -> "پینگ: ${server.pingMs}ms"
                            else -> "پینگ: -- ms"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (server.isConfigured) TextPrimary else AmberPulse,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(NeonViolet),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "انتخاب‌شده",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeedPillColumn(
    title: String,
    rateText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = SecureEmerald, modifier = Modifier.size(15.dp))
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Text(
            text = rateText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = TextPrimary
        )
    }
}

@Composable
private fun VpnPowerOrb(
    tunnelState: VpnTunnelState,
    isProvisioning: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )

    val isAnimated = isProvisioning ||
        tunnelState == VpnTunnelState.CONNECTED ||
        tunnelState == VpnTunnelState.CONNECTING ||
        tunnelState == VpnTunnelState.RECONNECTING

    Box(
        modifier = Modifier
            .size(144.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("vpn_connect_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val ringFactor = if (isAnimated) pulse else 0.96f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = radius
                ),
                radius = radius * ringFactor
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.45f),
                radius = radius * 0.84f,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(SurfaceHighlight, Color(0xFF160B36))
                ),
                radius = radius * 0.72f
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(LavenderGlow, accentColor)
                ),
                radius = radius * 0.72f,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        Icon(
            imageVector = Icons.Filled.PowerSettingsNew,
            contentDescription = "دکمه اتصال و قطع اتصال VPN",
            tint = if (tunnelState == VpnTunnelState.CONNECTED) SecureEmerald else Color.White,
            modifier = Modifier.size(44.dp)
        )
    }
}

fun formatSpeedRate(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0.0 KB/s"
    val kbps = bytesPerSec / 1024.0
    val mbps = (bytesPerSec * 8.0) / 1_000_000.0
    return if (mbps >= 1.0) {
        String.format("%.1f Mbps", mbps)
    } else {
        String.format("%.1f KB/s", kbps)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        else -> String.format("%.0f KB", kb)
    }
}

fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format("%02d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}
