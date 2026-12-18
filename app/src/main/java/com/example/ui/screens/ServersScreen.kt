package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NetworkPing
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ServerCountry
import com.example.model.ServerProfile
import com.example.ui.PariaUiState
import com.example.ui.components.CircularCountryFlag
import com.example.ui.components.GlowingEarthNetworkGraphic
import com.example.ui.components.SignalStrengthBars
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.DeepPlum
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SecureEmerald
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ServersScreen(
    state: PariaUiState,
    onBack: () -> Unit,
    onSelectServer: (String) -> Unit,
    onStartConnection: () -> Unit,
    onPingAll: () -> Unit,
    onAutoPickFastest: () -> Unit,
    onPingServer: (ServerProfile) -> Unit,
    onRunSpeedTestForServer: (ServerProfile) -> Unit,
    onEditServerConfig: (ServerProfile?) -> Unit,
    onProvisionWarp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0622), ObsidianBg)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header matching right mockup: Back + انتخاب سرور + Ping All
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("servers_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = "انتخاب سرور",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onPingAll, modifier = Modifier.testTag("ping_all_servers_button")) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "پینگ همه سرورها",
                        tint = LavenderGlow
                    )
                }
            }

            // Stacked Server Radio Cards matching right mockup
            state.servers.forEach { server ->
                val isSelected = server.id == state.selectedServerId
                val englishSubtitle = when (server.country) {
                    ServerCountry.GERMANY -> "Germany"
                    ServerCountry.USA -> "United States"
                    ServerCountry.CLOUDFLARE_AUTO -> if (server.endpointHost != null && server.endpointPort != null) {
                        "${server.endpointHost}:${server.endpointPort} • Cloudflare WARP"
                    } else {
                        "Cloudflare WARP (Auto)"
                    }
                    ServerCountry.CUSTOM -> server.endpointHost ?: "Custom WireGuard"
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            when {
                                server.id.startsWith("warp_") && !server.isConfigured -> onProvisionWarp()
                                server.isConfigured -> onSelectServer(server.id)
                                else -> onEditServerConfig(server)
                            }
                        }
                        .testTag("server_card_${server.id}"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) Color(0xFF1F114C) else SurfaceDark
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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                CircularCountryFlag(country = server.country, size = 38.dp)
                                Column {
                                    Text(
                                        text = server.nameFa,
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (server.isPinging) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = NeonViolet
                                    )
                                } else {
                                    SignalStrengthBars(
                                        pingMs = server.pingMs,
                                        isConfigured = server.isConfigured
                                    )
                                }

                                Text(
                                    text = when {
                                        server.pingMs != null -> "${server.pingMs}ms"
                                        server.isConfigured -> "-- ms"
                                        server.id.startsWith("warp_") -> "خودکار"
                                        else -> "بی‌کانفیگ"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = if (server.isConfigured) TextPrimary else AmberPulse
                                )

                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        when {
                                            server.id.startsWith("warp_") && !server.isConfigured -> onProvisionWarp()
                                            server.isConfigured -> onSelectServer(server.id)
                                            else -> onEditServerConfig(server)
                                        }
                                    },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = NeonViolet,
                                        unselectedColor = TextSecondary
                                    )
                                )
                            }
                        }

                        // Secondary inline actions (Ping / Speed Test / Edit .conf)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    server.isConfigured && server.id.startsWith("warp_") ->
                                        "${server.cityFa} • فایل .conf آماده"
                                    server.isConfigured -> server.endpointHost ?: "آماده اتصال"
                                    server.id.startsWith("warp_") -> "دریافت خودکار کلید و فایل .conf بدون نیاز به فایل"
                                    else -> "برای اتصال، فایل .conf مجاز وارد کنید"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (server.isConfigured) SecureEmerald else TextSecondary,
                                modifier = Modifier.weight(1f)
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onPingServer(server) },
                                    modifier = Modifier.testTag("ping_server_${server.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.NetworkPing,
                                        contentDescription = "پینگ واقعی",
                                        tint = LavenderGlow,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRunSpeedTestForServer(server) },
                                    modifier = Modifier.testTag("speed_test_server_${server.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Speed,
                                        contentDescription = "تست سرعت",
                                        tint = NeonViolet,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onEditServerConfig(server) },
                                    modifier = Modifier.testTag("edit_config_${server.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "وارد کردن یا ویرایش کانفیگ",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Highlighted "اتصال سریع و پایدار" Card matching right mockup
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onAutoPickFastest)
                    .testTag("pick_fastest_server_button"),
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = AmberPulse,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "اتصال سریع و پایدار",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "انتخاب خودکار کم‌پینگ‌ترین سرور برای رایتل، ایرانسل و همراه اول",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 3 Green Checkmark Feature Rows matching right mockup
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeatureCheckRow("رمزنگاری پیشرفته (WireGuard)")
                FeatureCheckRow("حفظ حریم خصوصی و Kill Switch ضد نشت")
                FeatureCheckRow("سوئیچ خودکار بین ۴ پورت بهینه سیم‌کارت")
            }

            OutlinedButton(
                onClick = onProvisionWarp,
                enabled = !state.isProvisioningServer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("rescan_carrier_warp_button"),
                border = BorderStroke(1.dp, NeonViolet),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonViolet)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state.isProvisioningServer) "در حال اسکن سرورهای سیم‌کارت…"
                    else "اسکن و بروزرسانی خودکار سرورهای سیم‌کارت"
                )
            }

            OutlinedButton(
                onClick = { onEditServerConfig(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_custom_server_button"),
                border = BorderStroke(1.dp, SurfaceStroke),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LavenderGlow)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("افزودن کانفیگ WireGuard دلخواه")
            }

            // Glowing Earth Globe Horizon matching right mockup
            GlowingEarthNetworkGraphic()

            // Full-width Gradient CTA Button "شروع اتصال"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(ElectricPurple, NeonViolet)
                        )
                    )
                    .clickable(enabled = !state.isProvisioningServer, onClick = onStartConnection)
                    .testTag("servers_start_connect_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.isProvisioningServer) "در حال دریافت سرور…" else "شروع اتصال",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun FeatureCheckRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = SecureEmerald,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary
        )
    }
}
