package com.macroflow.app.ui.keyboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.datastore.KeyboardRepository
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.KeyboardCustomizationSettings
import com.macroflow.core.model.KeyboardMacroButton
import com.macroflow.core.model.KeyboardMacroCollection
import com.macroflow.core.model.KeyboardMacroIcon
import com.macroflow.core.model.KeyboardThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class KeyboardUiState(
    val collections: List<KeyboardMacroCollection> = emptyList(),
    val activeCollectionId: String = "",
    val settings: KeyboardCustomizationSettings = KeyboardCustomizationSettings(),
    val automationProfiles: List<AutomationProfile> = emptyList(),
    val macroEditorDraft: MacroEditorDraft? = null,
    val showCreateCollectionDialog: Boolean = false,
    val showRenameCollectionDialog: Boolean = false,
    val scratchpadText: String = ""
) {
    val activeCollection: KeyboardMacroCollection?
        get() = collections.firstOrNull { it.id == activeCollectionId } ?: collections.firstOrNull()
}

data class MacroEditorDraft(
    val existingId: String? = null,
    val label: String = "",
    val textToInsert: String = "",
    val icon: KeyboardMacroIcon = KeyboardMacroIcon.BOLT,
    val pressEnterAfterInsert: Boolean = false
)

class KeyboardViewModel(
    private val keyboardRepository: KeyboardRepository,
    automationRepository: AutomationRepository
) : ViewModel() {

    private val macroDraftFlow = MutableStateFlow<MacroEditorDraft?>(null)
    private val createCollectionDialogFlow = MutableStateFlow(false)
    private val renameCollectionDialogFlow = MutableStateFlow(false)
    private val scratchpadFlow = MutableStateFlow("")

    private val dialogStateFlow = combine(
        macroDraftFlow,
        createCollectionDialogFlow,
        renameCollectionDialogFlow,
        scratchpadFlow
    ) { draft, createCol, renameCol, scratch ->
        DialogMeta(draft, createCol, renameCol, scratch)
    }

    val uiState: StateFlow<KeyboardUiState> = combine(
        keyboardRepository.collections,
        keyboardRepository.activeCollectionId,
        keyboardRepository.customizationSettings,
        automationRepository.profiles,
        dialogStateFlow
    ) { collections, activeId, settings, profiles, dialogs ->
        KeyboardUiState(
            collections = collections,
            activeCollectionId = activeId,
            settings = settings,
            automationProfiles = profiles,
            macroEditorDraft = dialogs.draft,
            showCreateCollectionDialog = dialogs.createCol,
            showRenameCollectionDialog = dialogs.renameCol,
            scratchpadText = dialogs.scratch
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = KeyboardUiState()
    )

    fun updateScratchpad(text: String) {
        scratchpadFlow.value = text
    }

    fun selectCollection(collectionId: String) {
        viewModelScope.launch { keyboardRepository.selectCollection(collectionId) }
    }

    fun openCreateCollectionDialog() {
        createCollectionDialogFlow.value = true
    }

    fun openRenameCollectionDialog() {
        renameCollectionDialogFlow.value = true
    }

    fun dismissCollectionDialogs() {
        createCollectionDialogFlow.value = false
        renameCollectionDialogFlow.value = false
    }

    fun createCollection(name: String) {
        createCollectionDialogFlow.value = false
        viewModelScope.launch { keyboardRepository.createCollection(name) }
    }

    fun renameActiveCollection(newName: String) {
        val activeId = uiState.value.activeCollection?.id ?: return
        renameCollectionDialogFlow.value = false
        viewModelScope.launch { keyboardRepository.renameCollection(activeId, newName) }
    }

    fun deleteActiveCollection() {
        val activeId = uiState.value.activeCollection?.id ?: return
        viewModelScope.launch { keyboardRepository.deleteCollection(activeId) }
    }

    fun restoreDefaultCollections() {
        viewModelScope.launch { keyboardRepository.restoreDefaultCollections() }
    }

    fun startCreateMacro() {
        macroDraftFlow.value = MacroEditorDraft()
    }

    fun startEditMacro(macro: KeyboardMacroButton) {
        macroDraftFlow.value = MacroEditorDraft(
            existingId = macro.id,
            label = macro.label,
            textToInsert = macro.textToInsert,
            icon = macro.icon,
            pressEnterAfterInsert = macro.pressEnterAfterInsert
        )
    }

    fun updateMacroDraft(transform: (MacroEditorDraft) -> MacroEditorDraft) {
        val current = macroDraftFlow.value ?: return
        macroDraftFlow.value = transform(current)
    }

    fun cancelMacroEditor() {
        macroDraftFlow.value = null
    }

    fun saveMacroDraft() {
        val draft = macroDraftFlow.value ?: return
        val collectionId = uiState.value.activeCollection?.id ?: return
        val cleanLabel = draft.label.trim()
        if (cleanLabel.isEmpty()) return

        val macro = KeyboardMacroButton(
            id = draft.existingId ?: UUID.randomUUID().toString(),
            label = cleanLabel,
            textToInsert = draft.textToInsert,
            icon = draft.icon,
            pressEnterAfterInsert = draft.pressEnterAfterInsert
        )
        macroDraftFlow.value = null
        viewModelScope.launch {
            if (draft.existingId == null) {
                keyboardRepository.addMacro(collectionId, macro)
            } else {
                keyboardRepository.updateMacro(collectionId, macro)
            }
        }
    }

    fun deleteMacro(macroId: String) {
        val collectionId = uiState.value.activeCollection?.id ?: return
        viewModelScope.launch { keyboardRepository.deleteMacro(collectionId, macroId) }
    }

    fun moveMacro(macroId: String, delta: Int) {
        val collectionId = uiState.value.activeCollection?.id ?: return
        viewModelScope.launch { keyboardRepository.moveMacro(collectionId, macroId, delta) }
    }

    fun setHeightPercent(percent: Int) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(heightPercent = percent) } }
    }

    fun setKeySizeScale(scale: Float) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(keySizeScale = scale) } }
    }

    fun setKeySpacingDp(dp: Int) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(keySpacingDp = dp) } }
    }

    fun setKeyCornerRadiusDp(dp: Int) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(keyCornerRadiusDp = dp) } }
    }

    fun setKeyboardTheme(theme: KeyboardThemeMode) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(themeMode = theme) } }
    }

    fun setShowMacroToolbar(show: Boolean) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(showMacroToolbar = show) } }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(hapticFeedbackEnabled = enabled) } }
    }

    fun setSoundFeedback(enabled: Boolean) {
        viewModelScope.launch { keyboardRepository.updateSettings { it.copy(soundFeedbackEnabled = enabled) } }
    }

    private data class DialogMeta(
        val draft: MacroEditorDraft?,
        val createCol: Boolean,
        val renameCol: Boolean,
        val scratch: String
    )

    companion object {
        fun provideFactory(
            keyboardRepository: KeyboardRepository,
            automationRepository: AutomationRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return KeyboardViewModel(keyboardRepository, automationRepository) as T
            }
        }
    }
}
