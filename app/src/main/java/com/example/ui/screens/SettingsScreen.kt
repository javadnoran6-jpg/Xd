package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DnsPreset
import com.example.model.SpeedOptimizationMode
import com.example.model.VpnTunnelState
import com.example.ui.PariaUiState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SecureEmerald
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    state: PariaUiState,
    onToggleKillSwitch: (Boolean) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleAutoSelectFastest: (Boolean) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onSelectOptimizationMode: (SpeedOptimizationMode) -> Unit,
    onSelectDnsPreset: (DnsPreset) -> Unit,
    onTestKillSwitch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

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
            Text(
                text = "تنظیمات امنیت و سرعت",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )

            // Kill Switch Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = NeonViolet)
                        Text(
                            text = "حفاظت نشت اطلاعات (Kill Switch)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SettingSwitchRow(
                        title = "Kill Switch خودکار برنامه",
                        subtitle = "در صورت قطع ناگهانی تونل VPN، ترافیک اینترنت بلافاصله با تونل قفل‌شونده مسدود می‌شود.",
                        checked = state.preferences.killSwitchEnabled,
                        onCheckedChange = onToggleKillSwitch,
                        testTag = "switch_kill_switch"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_system_vpn_settings"),
                            border = BorderStroke(1.dp, SurfaceStroke),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LavenderGlow)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Always-On سیستم")
                        }

                        Button(
                            onClick = onTestKillSwitch,
                            enabled = state.tunnelState == VpnTunnelState.CONNECTED && state.preferences.killSwitchEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_kill_switch_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonAlert,
                                disabledContainerColor = SurfaceCard
                            )
                        ) {
                            Text("تست Kill Switch")
                        }
                    }
                }
            }

            // Speed & Latency Optimization Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Speed, contentDescription = null, tint = SecureEmerald)
                        Text(
                            text = "بهینه‌سازی سرعت و کاهش پینگ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SpeedOptimizationMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectOptimizationMode(mode) }
                                .padding(vertical = 4.dp)
                                .testTag("opt_mode_${mode.name}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.preferences.optimizationMode == mode,
                                onClick = { onSelectOptimizationMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = NeonViolet)
                            )
                            Text(
                                text = mode.labelFa,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // DNS Low-Latency Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Dns, contentDescription = null, tint = LavenderGlow)
                        Text(
                            text = "انتخاب DNS کم‌تأخیر",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    DnsPreset.entries.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDnsPreset(preset) }
                                .padding(vertical = 4.dp)
                                .testTag("dns_preset_${preset.name}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.preferences.dnsPreset == preset,
                                onClick = { onSelectDnsPreset(preset) },
                                colors = RadioButtonDefaults.colors(selectedColor = NeonViolet)
                            )
                            Text(
                                text = preset.labelFa,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // Stability & Battery Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = NeonViolet)
                        Text(
                            text = "پایداری اتصال و مصرف باتری",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SettingSwitchRow(
                        title = "اتصال مجدد خودکار پس از قطعی",
                        subtitle = "در صورت تغییر شبکه یا افت موقت اینترنت، تونل به‌صورت خودکار بازیابی می‌شود.",
                        checked = state.preferences.autoReconnect,
                        onCheckedChange = onToggleAutoReconnect,
                        testTag = "switch_auto_reconnect"
                    )

                    SettingSwitchRow(
                        title = "انتخاب خودکار سریع‌ترین سرور",
                        subtitle = "هنگام اتصال یا خطا، کم‌پینگ‌ترین سرور آلمان یا آمریکا را به‌صورت خودکار برمی‌گزیند.",
                        checked = state.preferences.autoSelectFastest,
                        onCheckedChange = onToggleAutoSelectFastest,
                        testTag = "switch_auto_fastest"
                    )

                    SettingSwitchRow(
                        title = "مصرف بهینه باتری",
                        subtitle = "کاهش نرخ به‌روزرسانی آمار در پس‌زمینه برای حفظ شارژ باتری.",
                        checked = state.preferences.batterySaverMode,
                        onCheckedChange = onToggleBatterySaver,
                        testTag = "switch_battery_saver"
                    )

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_battery_settings_button"),
                        border = BorderStroke(1.dp, ElectricPurple),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LavenderGlow)
                    ) {
                        Text(
                            if (state.isBatteryOptimizationIgnored) {
                                "بهینه‌سازی باتری برای ثبات پس‌زمینه تنظیم شده است"
                            } else {
                                "تنظیم استثنای بهینه‌سازی باتری سیستم"
                            }
                        )
                    }
                }
            }

            // Build & Security Transparency Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, SurfaceStroke),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = SecureEmerald)
                        Text(
                            text = "Paria VPN 2.0 • معماری واقعی",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "موتور: WireGuard GoBackend (arm64-v8a) • پشتیبانی از Android 10 تا Android 16 (API ${Build.VERSION.SDK_INT} فعلی) • بدون ذخیره کلید خصوصی در کد منبع.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextPrimary,
                checkedTrackColor = ElectricPurple,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceCard
            )
        )
    }
}
