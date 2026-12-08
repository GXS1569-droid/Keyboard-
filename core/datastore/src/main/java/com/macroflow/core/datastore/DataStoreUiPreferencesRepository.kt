package com.macroflow.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.macroflow.core.model.AppCustomizationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface UiPreferencesRepository {
    val appSettings: Flow<AppCustomizationSettings>
    suspend fun updateAppSettings(transform: (AppCustomizationSettings) -> AppCustomizationSettings)
}

class DataStoreUiPreferencesRepository(
    private val context: Context
) : UiPreferencesRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private object Keys {
        val APP_CUSTOMIZATION_JSON = stringPreferencesKey("app_customization_settings_json")
    }

    override val appSettings: Flow<AppCustomizationSettings> = context.macroFlowDataStore.data.map { prefs ->
        val raw = prefs[Keys.APP_CUSTOMIZATION_JSON]
        if (raw.isNullOrBlank()) {
            AppCustomizationSettings()
        } else {
            runCatching { json.decodeFromString<AppCustomizationSettings>(raw) }
                .getOrDefault(AppCustomizationSettings())
        }
    }

    override suspend fun updateAppSettings(
        transform: (AppCustomizationSettings) -> AppCustomizationSettings
    ) {
        context.macroFlowDataStore.edit { prefs ->
            val current = prefs[Keys.APP_CUSTOMIZATION_JSON]?.let {
                runCatching { json.decodeFromString<AppCustomizationSettings>(it) }
                    .getOrNull()
            } ?: AppCustomizationSettings()
            val updated = transform(current).let {
                it.copy(cardCornerRadiusDp = it.cardCornerRadiusDp.coerceIn(6, 28))
            }
            prefs[Keys.APP_CUSTOMIZATION_JSON] = json.encodeToString(updated)
        }
    }
}
