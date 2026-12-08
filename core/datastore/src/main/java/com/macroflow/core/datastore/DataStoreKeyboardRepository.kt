package com.macroflow.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.macroflow.core.model.DEFAULT_KEYBOARD_COLLECTION_ID
import com.macroflow.core.model.KeyboardCustomizationSettings
import com.macroflow.core.model.KeyboardMacroButton
import com.macroflow.core.model.KeyboardMacroCollection
import com.macroflow.core.model.KeyboardMacroIcon
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

interface KeyboardRepository {
    val collections: Flow<List<KeyboardMacroCollection>>
    val activeCollectionId: Flow<String>
    val customizationSettings: Flow<KeyboardCustomizationSettings>

    suspend fun currentCollections(): List<KeyboardMacroCollection>
    suspend fun currentSettings(): KeyboardCustomizationSettings

    suspend fun selectCollection(collectionId: String)
    suspend fun createCollection(name: String): KeyboardMacroCollection
    suspend fun renameCollection(collectionId: String, newName: String)
    suspend fun deleteCollection(collectionId: String)

    suspend fun addMacro(collectionId: String, macro: KeyboardMacroButton)
    suspend fun updateMacro(collectionId: String, macro: KeyboardMacroButton)
    suspend fun deleteMacro(collectionId: String, macroId: String)
    suspend fun moveMacro(collectionId: String, macroId: String, delta: Int)
    suspend fun restoreDefaultCollections()

    suspend fun updateSettings(transform: (KeyboardCustomizationSettings) -> KeyboardCustomizationSettings)
}

class DataStoreKeyboardRepository(
    private val context: Context
) : KeyboardRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private object Keys {
        val COLLECTIONS_JSON = stringPreferencesKey("keyboard_collections_json")
        val COLLECTIONS_INITIALIZED = booleanPreferencesKey("keyboard_collections_initialized")
        val ACTIVE_COLLECTION_ID = stringPreferencesKey("keyboard_active_collection_id")
        val SETTINGS_JSON = stringPreferencesKey("keyboard_settings_json")
    }

    private val defaultCollections: List<KeyboardMacroCollection> = listOf(
        KeyboardMacroCollection(
            id = DEFAULT_KEYBOARD_COLLECTION_ID,
            name = "Default Macros",
            macros = listOf(
                KeyboardMacroButton(
                    id = "macro-continue",
                    label = "Continue",
                    textToInsert = "Continue",
                    icon = KeyboardMacroIcon.PLAY,
                    pressEnterAfterInsert = false
                ),
                KeyboardMacroButton(
                    id = "macro-enter",
                    label = "Enter",
                    textToInsert = "",
                    icon = KeyboardMacroIcon.SEND,
                    pressEnterAfterInsert = true
                ),
                KeyboardMacroButton(
                    id = "macro-git-status",
                    label = "Git Status",
                    textToInsert = "git status",
                    icon = KeyboardMacroIcon.TERMINAL,
                    pressEnterAfterInsert = true
                ),
                KeyboardMacroButton(
                    id = "macro-custom-1",
                    label = "Custom 1",
                    textToInsert = "Summarize the key points so far.",
                    icon = KeyboardMacroIcon.STAR,
                    pressEnterAfterInsert = false
                )
            )
        ),
        KeyboardMacroCollection(
            id = "collection-dev-prompts",
            name = "Code & Prompts",
            macros = listOf(
                KeyboardMacroButton(
                    id = "macro-review",
                    label = "Review",
                    textToInsert = "Review for edge cases and regressions.",
                    icon = KeyboardMacroIcon.CODE,
                    pressEnterAfterInsert = false
                ),
                KeyboardMacroButton(
                    id = "macro-test",
                    label = "Run Tests",
                    textToInsert = "./gradlew testDebugUnitTest",
                    icon = KeyboardMacroIcon.TERMINAL,
                    pressEnterAfterInsert = true
                ),
                KeyboardMacroButton(
                    id = "macro-next",
                    label = "Next Step",
                    textToInsert = "Proceed to the next step.",
                    icon = KeyboardMacroIcon.CHAT,
                    pressEnterAfterInsert = true
                )
            )
        )
    )

    override val collections: Flow<List<KeyboardMacroCollection>> = context.macroFlowDataStore.data.map { prefs ->
        decodeCollections(prefs)
    }

    override val activeCollectionId: Flow<String> = context.macroFlowDataStore.data.map { prefs ->
        val cols = decodeCollections(prefs)
        val saved = prefs[Keys.ACTIVE_COLLECTION_ID]
        if (saved != null && cols.any { it.id == saved }) saved
        else cols.firstOrNull()?.id ?: DEFAULT_KEYBOARD_COLLECTION_ID
    }

    override val customizationSettings: Flow<KeyboardCustomizationSettings> = context.macroFlowDataStore.data.map { prefs ->
        decodeSettings(prefs)
    }

    override suspend fun currentCollections(): List<KeyboardMacroCollection> = collections.first()

    override suspend fun currentSettings(): KeyboardCustomizationSettings = customizationSettings.first()

    override suspend fun selectCollection(collectionId: String) {
        context.macroFlowDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_COLLECTION_ID] = collectionId
        }
    }

    override suspend fun createCollection(name: String): KeyboardMacroCollection {
        val created = KeyboardMacroCollection(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Custom Collection" },
            macros = emptyList()
        )
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeCollections(prefs)
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(current + created)
            prefs[Keys.ACTIVE_COLLECTION_ID] = created.id
        }
        return created
    }

    override suspend fun renameCollection(collectionId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        context.macroFlowDataStore.edit { prefs ->
            val updated = decodeCollections(prefs).map {
                if (it.id == collectionId) it.copy(name = clean) else it
            }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun deleteCollection(collectionId: String) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeCollections(prefs)
            if (current.size <= 1) return@edit
            val updated = current.filterNot { it.id == collectionId }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
            if (prefs[Keys.ACTIVE_COLLECTION_ID] == collectionId) {
                prefs[Keys.ACTIVE_COLLECTION_ID] = updated.first().id
            }
        }
    }

    override suspend fun addMacro(collectionId: String, macro: KeyboardMacroButton) {
        context.macroFlowDataStore.edit { prefs ->
            val updated = decodeCollections(prefs).map { collection ->
                if (collection.id == collectionId) {
                    collection.copy(macros = collection.macros + macro)
                } else {
                    collection
                }
            }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun updateMacro(collectionId: String, macro: KeyboardMacroButton) {
        context.macroFlowDataStore.edit { prefs ->
            val updated = decodeCollections(prefs).map { collection ->
                if (collection.id == collectionId) {
                    collection.copy(macros = collection.macros.map { if (it.id == macro.id) macro else it })
                } else {
                    collection
                }
            }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun deleteMacro(collectionId: String, macroId: String) {
        context.macroFlowDataStore.edit { prefs ->
            val updated = decodeCollections(prefs).map { collection ->
                if (collection.id == collectionId) {
                    collection.copy(macros = collection.macros.filterNot { it.id == macroId })
                } else {
                    collection
                }
            }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun moveMacro(collectionId: String, macroId: String, delta: Int) {
        if (delta == 0) return
        context.macroFlowDataStore.edit { prefs ->
            val updated = decodeCollections(prefs).map { collection ->
                if (collection.id == collectionId) {
                    val list = collection.macros.toMutableList()
                    val index = list.indexOfFirst { it.id == macroId }
                    if (index >= 0) {
                        val target = (index + delta).coerceIn(0, list.lastIndex)
                        if (target != index) {
                            val item = list.removeAt(index)
                            list.add(target, item)
                        }
                    }
                    collection.copy(macros = list)
                } else {
                    collection
                }
            }
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun restoreDefaultCollections() {
        context.macroFlowDataStore.edit { prefs ->
            prefs[Keys.COLLECTIONS_INITIALIZED] = true
            prefs[Keys.COLLECTIONS_JSON] = json.encodeToString(defaultCollections)
            prefs[Keys.ACTIVE_COLLECTION_ID] = DEFAULT_KEYBOARD_COLLECTION_ID
        }
    }

    override suspend fun updateSettings(transform: (KeyboardCustomizationSettings) -> KeyboardCustomizationSettings) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeSettings(prefs)
            val next = transform(current).let { s ->
                s.copy(
                    heightPercent = s.heightPercent.coerceIn(75, 130),
                    keySizeScale = s.keySizeScale.coerceIn(0.85f, 1.25f),
                    keySpacingDp = s.keySpacingDp.coerceIn(1, 10),
                    keyCornerRadiusDp = s.keyCornerRadiusDp.coerceIn(2, 18)
                )
            }
            prefs[Keys.SETTINGS_JSON] = json.encodeToString(next)
        }
    }

    private fun decodeCollections(prefs: Preferences): List<KeyboardMacroCollection> {
        val initialized = prefs[Keys.COLLECTIONS_INITIALIZED] ?: false
        val raw = prefs[Keys.COLLECTIONS_JSON]
        if (!initialized && raw.isNullOrBlank()) return defaultCollections
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<KeyboardMacroCollection>>(raw) }
            .getOrDefault(defaultCollections)
    }

    private fun decodeSettings(prefs: Preferences): KeyboardCustomizationSettings {
        val raw = prefs[Keys.SETTINGS_JSON] ?: return KeyboardCustomizationSettings()
        return runCatching { json.decodeFromString<KeyboardCustomizationSettings>(raw) }
            .getOrDefault(KeyboardCustomizationSettings())
    }
}
