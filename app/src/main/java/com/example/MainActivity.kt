package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ServerProfile
import com.example.ui.MainViewModel
import com.example.ui.components.ServerConfigSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpeedTestScreen
import com.example.ui.theme.DeepPlum
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElev
import com.example.ui.theme.PariaVpnTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

private enum class PariaTab(
    val titleFa: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("اتصال", Icons.Filled.Shield, Icons.Outlined.Shield),
    SERVERS("سرورها", Icons.Filled.Language, Icons.Outlined.Language),
    SPEED_TEST("تست سرعت", Icons.Filled.Speed, Icons.Outlined.Speed),
    SETTINGS("تنظیمات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianElev.toArgb())
        )
        setContent {
            PariaVpnTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PariaVpnApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onUiLifecycleChanged(true)
        viewModel.refreshDiagnostics()
    }

    override fun onStop() {
        viewModel.onUiLifecycleChanged(false)
        super.onStop()
    }
}

@Composable
private fun PariaVpnApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(PariaTab.DASHBOARD) }
    var configSheetTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var showConfigSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVpnPermissionGranted()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Notification visibility handled gracefully by OS */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.statusBannerMessage) {
        val msg = state.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    if (currentTab != PariaTab.DASHBOARD) {
        BackHandler {
            currentTab = PariaTab.DASHBOARD
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianElev,
                        contentColor = TextPrimary
                    ) {
                        PariaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.titleFa
                                    )
                                },
                                label = { Text(tab.titleFa) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LavenderGlow,
                                    selectedTextColor = LavenderGlow,
                                    indicatorColor = DeepPlum,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianElev,
                        contentColor = TextPrimary
                    ) {
                        PariaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.titleFa
                                    )
                                },
                                label = { Text(tab.titleFa) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = LavenderGlow,
                                    selectedTextColor = LavenderGlow,
                                    indicatorColor = DeepPlum,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (currentTab) {
                        PariaTab.DASHBOARD -> DashboardScreen(
                            state = state,
                            onPowerClick = {
                                viewModel.connectOrDisconnect(
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) },
                                    onNeedConfig = { server ->
                                        configSheetTarget = server
                                        showConfigSheet = true
                                    }
                                )
                            },
                            onSelectServer = { id -> viewModel.selectServer(id) },
                            onOpenServers = { currentTab = PariaTab.SERVERS },
                            onOpenSettings = { currentTab = PariaTab.SETTINGS },
                            onConfigureServer = { server ->
                                configSheetTarget = server
                                showConfigSheet = true
                            },
                            onProvisionWarp = {
                                viewModel.provisionAndConnectWarp(
                                    autoConnect = true,
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                                )
                            },
                            onDisableLockdown = viewModel::disableManualLockdown
                        )

                        PariaTab.SERVERS -> ServersScreen(
                            state = state,
                            onBack = { currentTab = PariaTab.DASHBOARD },
                            onSelectServer = { id ->
                                viewModel.selectServer(id)
                            },
                            onStartConnection = {
                                currentTab = PariaTab.DASHBOARD
                                viewModel.connectOrDisconnect(
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) },
                                    onNeedConfig = { server ->
                                        configSheetTarget = server
                                        showConfigSheet = true
                                    }
                                )
                            },
                            onPingAll = viewModel::pingAllConfiguredServers,
                            onAutoPickFastest = viewModel::selectFastestServerNow,
                            onPingServer = { server ->
                                viewModel.pingServer(server)
                            },
                            onRunSpeedTestForServer = { server ->
                                currentTab = PariaTab.SPEED_TEST
                                viewModel.startSpeedTest(server)
                            },
                            onEditServerConfig = { server ->
                                configSheetTarget = server
                                showConfigSheet = true
                            },
                            onProvisionWarp = {
                                viewModel.provisionAndConnectWarp(
                                    autoConnect = true,
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                                )
                            }
                        )

                        PariaTab.SPEED_TEST -> SpeedTestScreen(
                            state = state,
                            onStartSpeedTest = viewModel::startSpeedTest,
                            onCancelSpeedTest = viewModel::cancelSpeedTest
                        )

                        PariaTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onToggleKillSwitch = viewModel::setKillSwitchEnabled,
                            onToggleAutoReconnect = viewModel::setAutoReconnect,
                            onToggleAutoSelectFastest = viewModel::setAutoSelectFastest,
                            onToggleBatterySaver = viewModel::setBatterySaverMode,
                            onSelectOptimizationMode = viewModel::setOptimizationMode,
                            onSelectDnsPreset = viewModel::setDnsPreset,
                            onTestKillSwitch = viewModel::testKillSwitchLockdown
                        )
                    }
                }
            }
        }
    }

    if (showConfigSheet) {
        ServerConfigSheet(
            targetServer = configSheetTarget,
            onDismiss = { showConfigSheet = false },
            onSaveConfig = { id, raw, onDone ->
                viewModel.importWireGuardConfig(id, raw, onDone)
            },
            onClearConfig = viewModel::clearServerConfig
        )
    }
}
