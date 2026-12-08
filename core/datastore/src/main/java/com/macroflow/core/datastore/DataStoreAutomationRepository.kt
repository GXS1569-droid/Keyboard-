package com.macroflow.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.macroflow.core.model.AutomationBehavior
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.DEFAULT_CHATGPT_PROFILE_ID
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.IntervalUnit
import com.macroflow.core.model.RuntimeAutomationState
import com.macroflow.core.model.TargetApplication
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.macroFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "macroflow_preferences"
)

interface AutomationRepository {
    val profiles: Flow<List<AutomationProfile>>
    val runtimeState: Flow<RuntimeAutomationState>
    val executionHistory: Flow<List<AutomationExecution>>
    val accessibilityDisclosureAccepted: Flow<Boolean>

    suspend fun currentRuntimeState(): RuntimeAutomationState
    suspend fun currentProfiles(): List<AutomationProfile>

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean)
    suspend fun saveProfile(profile: AutomationProfile)
    suspend fun updateProfile(profile: AutomationProfile)
    suspend fun duplicateProfile(profileId: String): AutomationProfile?
    suspend fun setProfileEnabled(profileId: String, enabled: Boolean)
    suspend fun deleteProfile(profileId: String)
    suspend fun restoreDefaultProfiles()
    suspend fun selectProfile(profileId: String)

    suspend fun updateRuntimeState(transform: (RuntimeAutomationState) -> RuntimeAutomationState)
    suspend fun appendHistory(entry: AutomationExecution)
    suspend fun clearHistory()
}

class DataStoreAutomationRepository(
    private val context: Context
) : AutomationRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private object Keys {
        val PROFILES_JSON = stringPreferencesKey("profiles_json")
        val PROFILES_INITIALIZED = booleanPreferencesKey("profiles_initialized")
        val RUNTIME_STATE_JSON = stringPreferencesKey("runtime_state_json")
        val HISTORY_JSON = stringPreferencesKey("history_json")
        val DISCLOSURE_ACCEPTED = booleanPreferencesKey("accessibility_disclosure_accepted")
    }

    private val defaultProfiles: List<AutomationProfile> = listOf(
        AutomationProfile(
            id = DEFAULT_CHATGPT_PROFILE_ID,
            name = "ChatGPT Continue Loop",
            textToPaste = "Continue",
            targetApplication = TargetApplication(
                packageName = CHATGPT_PACKAGE_NAME,
                displayName = "ChatGPT",
                isChatGptDefault = true
            ),
            schedule = AutomationSchedule(
                initialDelayAmount = 30L,
                initialDelayUnit = IntervalUnit.MINUTES,
                repeatIntervalAmount = 30L,
                repeatIntervalUnit = IntervalUnit.MINUTES,
                maxRepetitions = 6
            ),
            autoSubmit = true,
            isEnabled = true,
            behavior = AutomationBehavior(
                pasteAutomatically = true,
                pressEnterAfterPaste = true,
                repeatAutomatically = true,
                pauseBetweenExecutionsSeconds = 0,
                stopWhenTargetUnreachable = true
            )
        ),
        AutomationProfile(
            id = "profile-chatgpt-summarize",
            name = "ChatGPT Summary Check-In",
            textToPaste = "Summarize progress so far and list the next 3 steps.",
            targetApplication = TargetApplication(
                packageName = CHATGPT_PACKAGE_NAME,
                displayName = "ChatGPT",
                isChatGptDefault = true
            ),
            schedule = AutomationSchedule(
                initialDelayAmount = 15L,
                initialDelayUnit = IntervalUnit.MINUTES,
                repeatIntervalAmount = 45L,
                repeatIntervalUnit = IntervalUnit.MINUTES,
                maxRepetitions = 4
            ),
            autoSubmit = false,
            isEnabled = true,
            behavior = AutomationBehavior(
                pasteAutomatically = true,
                pressEnterAfterPaste = false,
                repeatAutomatically = true,
                pauseBetweenExecutionsSeconds = 5,
                stopWhenTargetUnreachable = true
            )
        )
    )

    override val profiles: Flow<List<AutomationProfile>> = context.macroFlowDataStore.data.map { prefs ->
        decodeProfiles(prefs)
    }

    override val runtimeState: Flow<RuntimeAutomationState> = context.macroFlowDataStore.data.map { prefs ->
        decodeState(prefs)
    }

    override val executionHistory: Flow<List<AutomationExecution>> = context.macroFlowDataStore.data.map { prefs ->
        val raw = prefs[Keys.HISTORY_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<AutomationExecution>>(raw) }
                .getOrDefault(emptyList())
        }
    }

    override val accessibilityDisclosureAccepted: Flow<Boolean> = context.macroFlowDataStore.data.map { prefs ->
        prefs[Keys.DISCLOSURE_ACCEPTED] ?: false
    }

    override suspend fun currentRuntimeState(): RuntimeAutomationState = runtimeState.first()

    override suspend fun currentProfiles(): List<AutomationProfile> = profiles.first()

    override suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        context.macroFlowDataStore.edit { prefs ->
            prefs[Keys.DISCLOSURE_ACCEPTED] = accepted
        }
    }

    override suspend fun saveProfile(profile: AutomationProfile) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeProfiles(prefs)
            val updated = current + profile
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(updated)
            val state = decodeState(prefs)
            if (state.selectedProfileId.isBlank() || current.isEmpty()) {
                prefs[Keys.RUNTIME_STATE_JSON] = json.encodeToString(
                    state.copy(selectedProfileId = profile.id)
                )
            }
        }
    }

    override suspend fun updateProfile(profile: AutomationProfile) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeProfiles(prefs)
            val updated = current.map { if (it.id == profile.id) profile else it }
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun duplicateProfile(profileId: String): AutomationProfile? {
        var duplicated: AutomationProfile? = null
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeProfiles(prefs)
            val source = current.firstOrNull { it.id == profileId } ?: return@edit
            val copy = source.copy(
                id = UUID.randomUUID().toString(),
                name = "${source.name} (Copy)"
            )
            duplicated = copy
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(current + copy)
        }
        return duplicated
    }

    override suspend fun setProfileEnabled(profileId: String, enabled: Boolean) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeProfiles(prefs)
            val updated = current.map {
                if (it.id == profileId) it.copy(isEnabled = enabled) else it
            }
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun deleteProfile(profileId: String) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeProfiles(prefs)
            val updated = current.filterNot { it.id == profileId }
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(updated)

            val state = decodeState(prefs)
            if (state.selectedProfileId == profileId) {
                val fallbackId = updated.firstOrNull()?.id ?: ""
                prefs[Keys.RUNTIME_STATE_JSON] = json.encodeToString(
                    state.copy(
                        selectedProfileId = fallbackId,
                        status = if (fallbackId.isEmpty()) AutomationStatus.IDLE else state.status,
                        nextExecutionEpochMs = if (fallbackId.isEmpty()) null else state.nextExecutionEpochMs,
                        nextExecutionElapsedMs = if (fallbackId.isEmpty()) null else state.nextExecutionElapsedMs
                    )
                )
            }
        }
    }

    override suspend fun restoreDefaultProfiles() {
        context.macroFlowDataStore.edit { prefs ->
            prefs[Keys.PROFILES_INITIALIZED] = true
            prefs[Keys.PROFILES_JSON] = json.encodeToString(defaultProfiles)
            val state = decodeState(prefs)
            prefs[Keys.RUNTIME_STATE_JSON] = json.encodeToString(
                state.copy(selectedProfileId = defaultProfiles.first().id)
            )
        }
    }

    override suspend fun selectProfile(profileId: String) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeState(prefs)
            prefs[Keys.RUNTIME_STATE_JSON] = json.encodeToString(
                current.copy(selectedProfileId = profileId)
            )
        }
    }

    override suspend fun updateRuntimeState(transform: (RuntimeAutomationState) -> RuntimeAutomationState) {
        context.macroFlowDataStore.edit { prefs ->
            val current = decodeState(prefs)
            prefs[Keys.RUNTIME_STATE_JSON] = json.encodeToString(transform(current))
        }
    }

    override suspend fun appendHistory(entry: AutomationExecution) {
        context.macroFlowDataStore.edit { prefs ->
            appendLogInEdit(prefs, entry)
        }
    }

    override suspend fun clearHistory() {
        context.macroFlowDataStore.edit { prefs ->
            prefs[Keys.HISTORY_JSON] = "[]"
        }
    }

    private fun decodeProfiles(prefs: Preferences): List<AutomationProfile> {
        val initialized = prefs[Keys.PROFILES_INITIALIZED] ?: false
        val raw = prefs[Keys.PROFILES_JSON]
        if (!initialized && raw.isNullOrBlank()) return defaultProfiles
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AutomationProfile>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodeState(prefs: Preferences): RuntimeAutomationState {
        val raw = prefs[Keys.RUNTIME_STATE_JSON] ?: return RuntimeAutomationState()
        return runCatching { json.decodeFromString<RuntimeAutomationState>(raw) }
            .getOrDefault(RuntimeAutomationState())
    }

    private fun appendLogInEdit(prefs: MutablePreferences, entry: AutomationExecution) {
        val existing = prefs[Keys.HISTORY_JSON]?.let {
            runCatching { json.decodeFromString<List<AutomationExecution>>(it) }.getOrDefault(emptyList())
        } ?: emptyList()
        val updated = (listOf(entry) + existing).take(50)
        prefs[Keys.HISTORY_JSON] = json.encodeToString(updated)
    }
}
