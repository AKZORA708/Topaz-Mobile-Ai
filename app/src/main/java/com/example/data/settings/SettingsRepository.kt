package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.OutputResolution
import com.example.data.model.QualityPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.topazSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "topaz_mobile_settings"
)

data class AppSettings(
    val darkTheme: Boolean = true,
    val defaultResolution: OutputResolution = OutputResolution.FHD_1080P,
    val defaultQuality: QualityPreset = QualityPreset.BALANCED,
    val hardwareAcceleration: Boolean = true,
    val thermalThrottleGuard: Boolean = true,
    val cloudEndpointUrl: String = "",
    val customModelPath: String = "",
    val customModelName: String = ""
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val HARDWARE_ACCEL = booleanPreferencesKey("hardware_acceleration")
        val THERMAL_GUARD = booleanPreferencesKey("thermal_throttle_guard")
        val CLOUD_ENDPOINT = stringPreferencesKey("cloud_endpoint_url")
        val CUSTOM_MODEL_PATH = stringPreferencesKey("custom_model_path")
        val CUSTOM_MODEL_NAME = stringPreferencesKey("custom_model_name")
    }

    val settings: Flow<AppSettings> = context.topazSettingsDataStore.data.map { prefs ->
        AppSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            defaultResolution = prefs[Keys.DEFAULT_RESOLUTION]
                ?.let { runCatching { OutputResolution.valueOf(it) }.getOrNull() }
                ?: OutputResolution.FHD_1080P,
            defaultQuality = prefs[Keys.DEFAULT_QUALITY]
                ?.let { runCatching { QualityPreset.valueOf(it) }.getOrNull() }
                ?: QualityPreset.BALANCED,
            hardwareAcceleration = prefs[Keys.HARDWARE_ACCEL] ?: true,
            thermalThrottleGuard = prefs[Keys.THERMAL_GUARD] ?: true,
            cloudEndpointUrl = prefs[Keys.CLOUD_ENDPOINT] ?: "",
            customModelPath = prefs[Keys.CUSTOM_MODEL_PATH] ?: "",
            customModelName = prefs[Keys.CUSTOM_MODEL_NAME] ?: ""
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.topazSettingsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDefaultResolution(resolution: OutputResolution) {
        context.topazSettingsDataStore.edit { it[Keys.DEFAULT_RESOLUTION] = resolution.name }
    }

    suspend fun setDefaultQuality(quality: QualityPreset) {
        context.topazSettingsDataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.name }
    }

    suspend fun setHardwareAcceleration(enabled: Boolean) {
        context.topazSettingsDataStore.edit { it[Keys.HARDWARE_ACCEL] = enabled }
    }

    suspend fun setThermalThrottleGuard(enabled: Boolean) {
        context.topazSettingsDataStore.edit { it[Keys.THERMAL_GUARD] = enabled }
    }

    suspend fun setCloudEndpointUrl(url: String) {
        context.topazSettingsDataStore.edit { it[Keys.CLOUD_ENDPOINT] = url.trim() }
    }

    suspend fun setCustomModel(path: String, name: String) {
        context.topazSettingsDataStore.edit {
            it[Keys.CUSTOM_MODEL_PATH] = path
            it[Keys.CUSTOM_MODEL_NAME] = name
        }
    }

    suspend fun clearCustomModel() {
        context.topazSettingsDataStore.edit {
            it.remove(Keys.CUSTOM_MODEL_PATH)
            it.remove(Keys.CUSTOM_MODEL_NAME)
        }
    }
}
