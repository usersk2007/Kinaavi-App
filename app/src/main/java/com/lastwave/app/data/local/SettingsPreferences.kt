package com.lastwave.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class HttpAddonConfig(
    val id: String = "",
    val url: String = "",
    val name: String = "",
    val enabled: Boolean = true,
)

data class MiscSettings(
    val isStudioMasterClarityEnabled: Boolean = true,
    val clarityPreset: Int = 0,
    val clarityAtmosBypass: Boolean = false,
    val httpAddons: List<HttpAddonConfig> = emptyList(),
) {
    val enabledHttpAddons: List<HttpAddonConfig>
        get() = httpAddons.filter { it.enabled && it.url.isNotBlank() }
}

@Singleton
class SettingsPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val appContext: Context,
) {
    private object Keys {
        val MUSIC_ENHANCER = booleanPreferencesKey("lw_music_enhancer")
        val CLARITY_PRESET = intPreferencesKey("lw_clarity_preset")
        val CLARITY_ATMOS_BYPASS = booleanPreferencesKey("lw_clarity_atmos_bypass")
        val HTTP_ADDONS_JSON = stringPreferencesKey("lw_http_addons_json")
        val ADDON_URL = stringPreferencesKey("lw_addon_url")
        val ADDON_NAME = stringPreferencesKey("lw_addon_name")
        val ADDON_ENABLED = booleanPreferencesKey("lw_addon_enabled")
    }

    val settings: Flow<MiscSettings> = dataStore.data
        .recoverPreferences("SettingsPreferences")
        .map { p ->
            val rawAddonsJson = p.readSafely(Keys.HTTP_ADDONS_JSON)
            val parsedAddons = if (!rawAddonsJson.isNullOrBlank()) {
                runCatching {
                    Json { ignoreUnknownKeys = true; isLenient = true }.decodeFromString<List<HttpAddonConfig>>(rawAddonsJson)
                }.getOrDefault(emptyList())
            } else emptyList()

            val legacyUrl = p.readSafely(Keys.ADDON_URL)?.trim().orEmpty()
            val legacyName = p.readSafely(Keys.ADDON_NAME)?.trim().orEmpty()
            val legacyEnabled = p.readSafely(Keys.ADDON_ENABLED) ?: true

            val resolvedAddons = when {
                parsedAddons.isNotEmpty() -> parsedAddons
                legacyUrl.isNotBlank() -> listOf(
                    HttpAddonConfig(
                        id = "default_legacy",
                        url = legacyUrl,
                        name = legacyName.ifBlank { "HTTP Addon" },
                        enabled = legacyEnabled,
                    )
                )
                else -> emptyList()
            }

            MiscSettings(
                isStudioMasterClarityEnabled = p.readSafely(Keys.MUSIC_ENHANCER) ?: true,
                clarityPreset = p.readSafely(Keys.CLARITY_PRESET) ?: 0,
                clarityAtmosBypass = p.readSafely(Keys.CLARITY_ATMOS_BYPASS) ?: false,
                httpAddons = resolvedAddons,
            )
        }
}
