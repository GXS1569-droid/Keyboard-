package com.macroflow.app.ui.automations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.TargetApplication
import com.macroflow.core.system.AndroidSystemInspector
import com.macroflow.core.system.InstalledTargetApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class AutomationsUiState(
    val profiles: List<AutomationProfile> = emptyList(),
    val selectedProfileId: String = "",
    val compatibleApps: List<InstalledTargetApp> = emptyList(),
    val isLoadingApps: Boolean = false,
    val activeDraft: ProfileDraft? = null,
    val validationErrors: List<String> = emptyList(),
    val showAppPickerDialog: Boolean = false,
    val profilePendingDelete: AutomationProfile? = null
)

class AutomationsViewModel(
    private val repository: AutomationRepository,
    private val systemInspector: AndroidSystemInspector
) : ViewModel() {

    private val compatibleAppsFlow = MutableStateFlow<List<InstalledTargetApp>>(emptyList())
    private val isLoadingAppsFlow = MutableStateFlow(false)
    private val activeDraftFlow = MutableStateFlow<ProfileDraft?>(null)
    private val validationErrorsFlow = MutableStateFlow<List<String>>(emptyList())
    private val showAppPickerFlow = MutableStateFlow(false)
    private val pendingDeleteFlow = MutableStateFlow<AutomationProfile?>(null)

    private val editorControlsFlow = combine(
        activeDraftFlow,
        validationErrorsFlow,
        showAppPickerFlow,
        pendingDeleteFlow
    ) { draft, errors, picker, deleteTarget ->
        EditorFlags(draft, errors, picker, deleteTarget)
    }

    val uiState: StateFlow<AutomationsUiState> = combine(
        repository.profiles,
        repository.runtimeState,
        compatibleAppsFlow,
        isLoadingAppsFlow,
        editorControlsFlow
    ) { profiles, runtime, apps, loadingApps, flags ->
        AutomationsUiState(
            profiles = profiles,
            selectedProfileId = runtime.selectedProfileId,
            compatibleApps = apps,
            isLoadingApps = loadingApps,
            activeDraft = flags.draft,
            validationErrors = flags.errors,
            showAppPickerDialog = flags.picker,
            profilePendingDelete = flags.deleteTarget
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AutomationsUiState()
    )

    init {
        refreshInstalledApps()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            isLoadingAppsFlow.value = true
            val discovered = withContext(Dispatchers.IO) {
                systemInspector.queryCompatibleApplications()
            }
            compatibleAppsFlow.value = discovered
            isLoadingAppsFlow.value = false
        }
    }

    fun isTargetInstalled(packageName: String): Boolean {
        val fromCache = compatibleAppsFlow.value.firstOrNull { it.target.packageName == packageName }
        return fromCache?.isInstalled ?: systemInspector.isPackageInstalled(packageName)
    }

    fun startCreateProfile() {
        val chatGptDefault = TargetApplication(
            packageName = CHATGPT_PACKAGE_NAME,
            displayName = "ChatGPT",
            isChatGptDefault = true
        )
        validationErrorsFlow.value = emptyList()
        activeDraftFlow.value = ProfileDraft(targetApplication = chatGptDefault)
    }

    fun startEditProfile(profile: AutomationProfile) {
        validationErrorsFlow.value = emptyList()
        activeDraftFlow.value = ProfileDraft.fromProfile(profile)
    }

    fun cancelEditor() {
        validationErrorsFlow.value = emptyList()
        showAppPickerFlow.value = false
        activeDraftFlow.value = null
    }

    fun updateDraft(transform: (ProfileDraft) -> ProfileDraft) {
        val current = activeDraftFlow.value ?: return
        activeDraftFlow.value = transform(current)
        if (validationErrorsFlow.value.isNotEmpty()) {
            validationErrorsFlow.value = emptyList()
        }
    }

    fun openTargetAppPicker() {
        refreshInstalledApps()
        showAppPickerFlow.value = true
    }

    fun closeTargetAppPicker() {
        showAppPickerFlow.value = false
    }

    fun selectTargetApp(target: TargetApplication) {
        updateDraft { it.copy(targetApplication = target) }
        showAppPickerFlow.value = false
    }

    fun saveDraft() {
        val draft = activeDraftFlow.value ?: return
        when (val result = ProfileValidator.validate(draft, UUID.randomUUID().toString())) {
            is ProfileValidationResult.Invalid -> {
                validationErrorsFlow.value = result.errors
            }
            is ProfileValidationResult.Valid -> {
                viewModelScope.launch {
                    if (draft.existingId == null) {
                        repository.saveProfile(result.profile)
                        repository.selectProfile(result.profile.id)
                    } else {
                        repository.updateProfile(result.profile)
                    }
                    validationErrorsFlow.value = emptyList()
                    activeDraftFlow.value = null
                }
            }
        }
    }

    fun selectActiveProfile(profileId: String) {
        viewModelScope.launch {
            repository.selectProfile(profileId)
        }
    }

    fun toggleProfileEnabled(profileId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setProfileEnabled(profileId, enabled)
        }
    }

    fun duplicateProfile(profileId: String) {
        viewModelScope.launch {
            repository.duplicateProfile(profileId)
        }
    }

    fun requestDeleteProfile(profile: AutomationProfile) {
        pendingDeleteFlow.value = profile
    }

    fun dismissDeleteDialog() {
        pendingDeleteFlow.value = null
    }

    fun confirmDeleteProfile() {
        val target = pendingDeleteFlow.value ?: return
        pendingDeleteFlow.value = null
        viewModelScope.launch {
            repository.deleteProfile(target.id)
        }
    }

    private data class EditorFlags(
        val draft: ProfileDraft?,
        val errors: List<String>,
        val picker: Boolean,
        val deleteTarget: AutomationProfile?
    )

    companion object {
        fun provideFactory(
            repository: AutomationRepository,
            systemInspector: AndroidSystemInspector
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AutomationsViewModel(repository, systemInspector) as T
            }
        }
    }
}
