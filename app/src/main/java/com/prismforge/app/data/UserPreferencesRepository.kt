package com.prismforge.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prismforge.app.model.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.prismForgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "prismforge_preferences"
)

data class UserPreferences(
    val pocketPalEndpointUrl: String = DEFAULT_ENDPOINT,
    val gpuAccelerationEnabled: Boolean = true,
    val tiledInferenceEnabled: Boolean = true,
    val stripExifByDefault: Boolean = true,
    val keepSrgbByDefault: Boolean = true,
    val lastExportFormat: ExportFormat = ExportFormat.JPEG,
    val lastExportQuality: Int = DEFAULT_EXPORT_QUALITY,
    val previewUnfoldedLayout: Boolean = false
) {
    companion object {
        const val DEFAULT_ENDPOINT = "http://127.0.0.1:8080/v1"
        const val DEFAULT_EXPORT_QUALITY = 95
    }
}

/**
 * Persistent app preferences backed strictly by on-device Jetpack DataStore.
 */
class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.prismForgeDataStore)

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            pocketPalEndpointUrl = prefs[KEY_ENDPOINT] ?: UserPreferences.DEFAULT_ENDPOINT,
            gpuAccelerationEnabled = prefs[KEY_GPU] ?: true,
            tiledInferenceEnabled = prefs[KEY_TILED] ?: true,
            stripExifByDefault = prefs[KEY_STRIP_EXIF] ?: true,
            keepSrgbByDefault = prefs[KEY_KEEP_SRGB] ?: true,
            lastExportFormat = parseExportFormat(prefs[KEY_EXPORT_FORMAT]),
            lastExportQuality = (prefs[KEY_EXPORT_QUALITY] ?: UserPreferences.DEFAULT_EXPORT_QUALITY).coerceIn(50, 100),
            previewUnfoldedLayout = prefs[KEY_PREVIEW_UNFOLDED] ?: false
        )
    }

    suspend fun setPocketPalEndpointUrl(url: String) {
        dataStore.edit { it[KEY_ENDPOINT] = url }
    }

    suspend fun setGpuAccelerationEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GPU] = enabled }
    }

    suspend fun setTiledInferenceEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_TILED] = enabled }
    }

    suspend fun setStripExifByDefault(enabled: Boolean) {
        dataStore.edit { it[KEY_STRIP_EXIF] = enabled }
    }

    suspend fun setKeepSrgbByDefault(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_SRGB] = enabled }
    }

    suspend fun setLastExportFormat(format: ExportFormat) {
        dataStore.edit { it[KEY_EXPORT_FORMAT] = format.name }
    }

    suspend fun setLastExportQuality(quality: Int) {
        dataStore.edit { it[KEY_EXPORT_QUALITY] = quality.coerceIn(50, 100) }
    }

    suspend fun setPreviewUnfoldedLayout(enabled: Boolean) {
        dataStore.edit { it[KEY_PREVIEW_UNFOLDED] = enabled }
    }

    companion object {
        val KEY_ENDPOINT = stringPreferencesKey("pocketpal_endpoint_url")
        val KEY_GPU = booleanPreferencesKey("gpu_acceleration_enabled")
        val KEY_TILED = booleanPreferencesKey("tiled_inference_enabled")
        val KEY_STRIP_EXIF = booleanPreferencesKey("strip_exif_by_default")
        val KEY_KEEP_SRGB = booleanPreferencesKey("keep_srgb_by_default")
        val KEY_EXPORT_FORMAT = stringPreferencesKey("last_export_format")
        val KEY_EXPORT_QUALITY = intPreferencesKey("last_export_quality")
        val KEY_PREVIEW_UNFOLDED = booleanPreferencesKey("preview_unfolded_layout")

        fun parseExportFormat(raw: String?): ExportFormat =
            ExportFormat.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: ExportFormat.JPEG
    }
}
