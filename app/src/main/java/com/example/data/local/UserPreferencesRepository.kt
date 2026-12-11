package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DohProvider
import com.example.model.TunnelProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aegisPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "aegis_warp_prefs")

enum class ThemeMode(val id: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system")
}

data class UserSettings(
    val selectedRegionId: String = "global_auto",
    val selectedProtocolId: String = TunnelProtocol.WARP_DOH.id,
    val selectedDohProviderId: String = DohProvider.CLOUDFLARE.id,
    val customDohUrl: String = "https://1.1.1.1/dns-query",
    val customEndpointHost: String = "",
    val ipv6GuardEnabled: Boolean = true,
    val autoAntiDpiMtu: Boolean = true,
    val customMtu: Int = 1380,
    val bypassedPackages: Set<String> = emptySet(),
    val languageCode: String = "fa",
    val themeMode: ThemeMode = ThemeMode.DARK
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val REGION_ID = stringPreferencesKey("region_id")
        val PROTOCOL_ID = stringPreferencesKey("protocol_id")
        val DOH_PROVIDER_ID = stringPreferencesKey("doh_provider_id")
        val CUSTOM_DOH_URL = stringPreferencesKey("custom_doh_url")
        val CUSTOM_ENDPOINT_HOST = stringPreferencesKey("custom_endpoint_host")
        val IPV6_GUARD = booleanPreferencesKey("ipv6_guard")
        val AUTO_ANTI_DPI_MTU = booleanPreferencesKey("auto_anti_dpi_mtu")
        val CUSTOM_MTU = intPreferencesKey("custom_mtu")
        val BYPASSED_PACKAGES = stringSetPreferencesKey("bypassed_packages")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.aegisPrefsDataStore.data.map { prefs ->
        UserSettings(
            selectedRegionId = prefs[Keys.REGION_ID] ?: "global_auto",
            selectedProtocolId = prefs[Keys.PROTOCOL_ID] ?: TunnelProtocol.WARP_DOH.id,
            selectedDohProviderId = prefs[Keys.DOH_PROVIDER_ID] ?: DohProvider.CLOUDFLARE.id,
            customDohUrl = prefs[Keys.CUSTOM_DOH_URL] ?: "https://1.1.1.1/dns-query",
            customEndpointHost = prefs[Keys.CUSTOM_ENDPOINT_HOST] ?: "",
            ipv6GuardEnabled = prefs[Keys.IPV6_GUARD] ?: true,
            autoAntiDpiMtu = prefs[Keys.AUTO_ANTI_DPI_MTU] ?: true,
            customMtu = prefs[Keys.CUSTOM_MTU] ?: 1380,
            bypassedPackages = prefs[Keys.BYPASSED_PACKAGES] ?: emptySet(),
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "fa",
            themeMode = ThemeMode.entries.firstOrNull { it.id == prefs[Keys.THEME_MODE] }
                ?: ThemeMode.DARK
        )
    }

    suspend fun setRegionAndApplyDefaults(
        regionId: String,
        protocolId: String,
        mtu: Int
    ) {
        context.aegisPrefsDataStore.edit { prefs ->
            prefs[Keys.REGION_ID] = regionId
            prefs[Keys.PROTOCOL_ID] = protocolId
            prefs[Keys.CUSTOM_MTU] = mtu
        }
    }

    suspend fun setProtocol(protocolId: String) {
        context.aegisPrefsDataStore.edit { it[Keys.PROTOCOL_ID] = protocolId }
    }

    suspend fun setDohProvider(providerId: String) {
        context.aegisPrefsDataStore.edit { it[Keys.DOH_PROVIDER_ID] = providerId }
    }

    suspend fun setCustomDohUrl(url: String) {
        context.aegisPrefsDataStore.edit { it[Keys.CUSTOM_DOH_URL] = url }
    }

    suspend fun setCustomEndpointHost(host: String) {
        context.aegisPrefsDataStore.edit { it[Keys.CUSTOM_ENDPOINT_HOST] = host }
    }

    suspend fun setIpv6Guard(enabled: Boolean) {
        context.aegisPrefsDataStore.edit { it[Keys.IPV6_GUARD] = enabled }
    }

    suspend fun setAutoAntiDpiMtu(enabled: Boolean) {
        context.aegisPrefsDataStore.edit { it[Keys.AUTO_ANTI_DPI_MTU] = enabled }
    }

    suspend fun setCustomMtu(mtu: Int) {
        context.aegisPrefsDataStore.edit { it[Keys.CUSTOM_MTU] = mtu.coerceIn(1200, 1500) }
    }

    suspend fun toggleBypassedPackage(packageName: String) {
        context.aegisPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.BYPASSED_PACKAGES] ?: emptySet()
            prefs[Keys.BYPASSED_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun setLanguageCode(code: String) {
        context.aegisPrefsDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.aegisPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }
}
