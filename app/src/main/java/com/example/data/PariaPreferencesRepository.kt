package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DnsPreset
import com.example.model.PariaPreferences
import com.example.model.SpeedOptimizationMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pariaDataStore: DataStore<Preferences> by preferencesDataStore(name = "paria_vpn_2_prefs")

class PariaPreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        val AUTO_SELECT_FASTEST = booleanPreferencesKey("auto_select_fastest")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val KILL_SWITCH_ENABLED = booleanPreferencesKey("kill_switch_enabled")
        val OPTIMIZATION_MODE = stringPreferencesKey("optimization_mode")
        val DNS_PRESET = stringPreferencesKey("dns_preset")
        val BATTERY_SAVER_MODE = booleanPreferencesKey("battery_saver_mode")
        val WARP_CONFIG_TEXT = stringPreferencesKey("warp_config_text")
        val WARP_POOL_JSON = stringPreferencesKey("warp_pool_configs_json")
        val DE_CONFIG_TEXT = stringPreferencesKey("de_config_text")
        val US_CONFIG_TEXT = stringPreferencesKey("us_config_text")
        val CUSTOM_SERVERS_JSON = stringPreferencesKey("custom_servers_json")
    }

    val preferencesFlow: Flow<PariaPreferences> = context.pariaDataStore.data.map { prefs ->
        val mode = prefs[Keys.OPTIMIZATION_MODE]?.let { name ->
            runCatching { SpeedOptimizationMode.valueOf(name) }.getOrNull()
        } ?: SpeedOptimizationMode.LOW_PING_MOBILE

        val dns = prefs[Keys.DNS_PRESET]?.let { name ->
            runCatching { DnsPreset.valueOf(name) }.getOrNull()
        } ?: DnsPreset.CLOUDFLARE

        PariaPreferences(
            selectedServerId = prefs[Keys.SELECTED_SERVER_ID] ?: "warp_auto",
            autoSelectFastest = prefs[Keys.AUTO_SELECT_FASTEST] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            killSwitchEnabled = prefs[Keys.KILL_SWITCH_ENABLED] ?: true,
            optimizationMode = mode,
            dnsPreset = dns,
            batterySaverMode = prefs[Keys.BATTERY_SAVER_MODE] ?: true,
            warpConfigText = prefs[Keys.WARP_CONFIG_TEXT],
            warpPoolConfigsJson = prefs[Keys.WARP_POOL_JSON] ?: "",
            deConfigText = prefs[Keys.DE_CONFIG_TEXT],
            usConfigText = prefs[Keys.US_CONFIG_TEXT],
            customServersJson = prefs[Keys.CUSTOM_SERVERS_JSON] ?: ""
        )
    }

    suspend fun setSelectedServerId(serverId: String) {
        context.pariaDataStore.edit { it[Keys.SELECTED_SERVER_ID] = serverId }
    }

    suspend fun setAutoSelectFastest(enabled: Boolean) {
        context.pariaDataStore.edit { it[Keys.AUTO_SELECT_FASTEST] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.pariaDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setKillSwitchEnabled(enabled: Boolean) {
        context.pariaDataStore.edit { it[Keys.KILL_SWITCH_ENABLED] = enabled }
    }

    suspend fun setOptimizationMode(mode: SpeedOptimizationMode) {
        context.pariaDataStore.edit { it[Keys.OPTIMIZATION_MODE] = mode.name }
    }

    suspend fun setDnsPreset(dnsPreset: DnsPreset) {
        context.pariaDataStore.edit { it[Keys.DNS_PRESET] = dnsPreset.name }
    }

    suspend fun setBatterySaverMode(enabled: Boolean) {
        context.pariaDataStore.edit { it[Keys.BATTERY_SAVER_MODE] = enabled }
    }

    suspend fun saveWarpPool(nodes: List<Pair<String, String>>) {
        context.pariaDataStore.edit { prefs ->
            val primary = nodes.firstOrNull { it.first == "warp_auto" }?.second
            if (!primary.isNullOrBlank()) {
                prefs[Keys.WARP_CONFIG_TEXT] = primary
            }
            val lines = nodes.filter { it.first != "warp_auto" }.map { (id, conf) ->
                val encoded = android.util.Base64.encodeToString(
                    conf.toByteArray(Charsets.UTF_8),
                    android.util.Base64.NO_WRAP
                )
                "$id:::$encoded"
            }
            prefs[Keys.WARP_POOL_JSON] = lines.joinToString("\n")
        }
    }

    suspend fun saveServerConfig(serverId: String, configText: String) {
        context.pariaDataStore.edit { prefs ->
            when {
                serverId == "warp_auto" -> prefs[Keys.WARP_CONFIG_TEXT] = configText
                serverId.startsWith("warp_edge_") -> {
                    val existing = prefs[Keys.WARP_POOL_JSON].orEmpty()
                    val lines = existing.lines().filter { it.isNotBlank() && !it.startsWith("$serverId:::") }.toMutableList()
                    val encoded = android.util.Base64.encodeToString(
                        configText.toByteArray(Charsets.UTF_8),
                        android.util.Base64.NO_WRAP
                    )
                    lines.add("$serverId:::$encoded")
                    prefs[Keys.WARP_POOL_JSON] = lines.joinToString("\n")
                }
                serverId == "de_primary" -> prefs[Keys.DE_CONFIG_TEXT] = configText
                serverId == "us_primary" -> prefs[Keys.US_CONFIG_TEXT] = configText
                else -> {
                    // Store custom server config in pipe-delimited safe key or custom map
                    val existing = prefs[Keys.CUSTOM_SERVERS_JSON].orEmpty()
                    val lines = existing.lines().filter { it.isNotBlank() && !it.startsWith("$serverId:::") }.toMutableList()
                    val encoded = android.util.Base64.encodeToString(
                        configText.toByteArray(Charsets.UTF_8),
                        android.util.Base64.NO_WRAP
                    )
                    lines.add("$serverId:::$encoded")
                    prefs[Keys.CUSTOM_SERVERS_JSON] = lines.joinToString("\n")
                }
            }
        }
    }

    suspend fun clearServerConfig(serverId: String) {
        context.pariaDataStore.edit { prefs ->
            when {
                serverId == "warp_auto" -> prefs.remove(Keys.WARP_CONFIG_TEXT)
                serverId.startsWith("warp_edge_") -> {
                    val existing = prefs[Keys.WARP_POOL_JSON].orEmpty()
                    val lines = existing.lines().filter { it.isNotBlank() && !it.startsWith("$serverId:::") }
                    prefs[Keys.WARP_POOL_JSON] = lines.joinToString("\n")
                }
                serverId == "de_primary" -> prefs.remove(Keys.DE_CONFIG_TEXT)
                serverId == "us_primary" -> prefs.remove(Keys.US_CONFIG_TEXT)
                else -> {
                    val existing = prefs[Keys.CUSTOM_SERVERS_JSON].orEmpty()
                    val lines = existing.lines().filter { it.isNotBlank() && !it.startsWith("$serverId:::") }
                    prefs[Keys.CUSTOM_SERVERS_JSON] = lines.joinToString("\n")
                }
            }
        }
    }
}
