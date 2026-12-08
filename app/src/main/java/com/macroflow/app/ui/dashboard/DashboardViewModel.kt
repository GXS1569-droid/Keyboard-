package com.macroflow.app.ui.dashboard

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.macroflow.core.automation.AutomationSchedulerContract
import com.macroflow.core.automation.ScheduleCalculator
import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.RuntimeAutomationState
import com.macroflow.core.model.SystemPermissionSnapshot
import com.macroflow.core.system.AndroidSystemInspector
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class DashboardViewModel(
    private val repository: AutomationRepository,
    private val systemInspector: AndroidSystemInspector,
    private val scheduler: AutomationSchedulerContract
) : ViewModel() {

    private val permissionSnapshotFlow = MutableStateFlow(
        systemInspector.inspect(CHATGPT_PACKAGE_NAME)
    )
    private val showStartDialogFlow = MutableStateFlow(false)
    private val showDisclosureDialogFlow = MutableStateFlow(false)
    private val bannerErrorFlow = MutableStateFlow<String?>(null)

    private val tickerFlow = flow {
        while (true) {
            emit(ClockSample(wallMs = System.currentTimeMillis(), elapsedMs = SystemClock.elapsedRealtime()))
            delay(500L)
        }
    }

    private val dialogAndErrorFlow = combine(
        permissionSnapshotFlow,
        showStartDialogFlow,
        showDisclosureDialogFlow,
        bannerErrorFlow
    ) { perms, startDialog, disclosureDialog, error ->
        Quad(perms, startDialog, disclosureDialog, error)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.profiles,
        repository.runtimeState,
        repository.executionHistory,
        repository.accessibilityDisclosureAccepted,
        tickerFlow,
        dialogAndErrorFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<AutomationProfile>
        val runtime = values[1] as RuntimeAutomationState
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<AutomationExecution>
        val disclosureAccepted = values[3] as Boolean
        val sample = values[4] as ClockSample
        @Suppress("UNCHECKED_CAST")
        val uiFlags = values[5] as Quad<SystemPermissionSnapshot, Boolean, Boolean, String?>

        val selected = profiles.firstOrNull { it.id == runtime.selectedProfileId }
            ?: profiles.firstOrNull()

        val countdownLabel = when {
            runtime.status == AutomationStatus.RUNNING && runtime.isInitialExecutionPending -> "First Execution"
            runtime.status == AutomationStatus.PAUSED -> "Remaining (Paused)"
            else -> "Next Execution"
        }

        val countdownText = when (runtime.status) {
            AutomationStatus.RUNNING -> {
                val remaining = runtime.nextExecutionElapsedMs?.let { (it - sample.elapsedMs).coerceAtLeast(0L) }
                    ?: runtime.nextExecutionEpochMs?.let { (it - sample.wallMs).coerceAtLeast(0L) }
                    ?: 0L
                formatDuration(remaining)
            }
            AutomationStatus.PAUSED -> {
                val remaining = runtime.remainingMillisOnPause ?: 0L
                formatDuration(remaining)
            }
            else -> "--:--:--"
        }

        val remainingRepsText = when {
            selected == null -> "--"
            selected.schedule.maxRepetitions == null -> "Unlimited"
            else -> {
                val remaining = ScheduleCalculator.computeRemainingRepetitions(
                    maxRepetitions = selected.schedule.maxRepetitions,
                    completedRepetitions = runtime.completedRepetitions
                ) ?: 0
                "$remaining of ${selected.schedule.maxRepetitions}"
            }
        }

        DashboardUiState(
            isLoading = false,
            profiles = profiles,
            selectedProfile = selected,
            runtimeState = runtime,
            countdownLabel = countdownLabel,
            countdownFormatted = countdownText,
            remainingRepetitionsLabel = remainingRepsText,
            lastExecutionSummary = runtime.lastExecutionResultSummary,
            recentHistory = history.take(8),
            allHistory = history,
            permissionSnapshot = uiFlags.first,
            accessibilityDisclosureAccepted = disclosureAccepted,
            showStartConfirmationDialog = uiFlags.second,
            showAccessibilityDisclosureDialog = uiFlags.third,
            bannerErrorMessage = uiFlags.fourth ?: runtime.lastError
        )
    }.catch { throwable ->
        emit(
            DashboardUiState(
                isLoading = false,
                bannerErrorMessage = throwable.localizedMessage ?: "Failed to read DataStore state."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(isLoading = true)
    )

    fun refreshSystemPermissions() {
        val targetPkg = uiState.value.selectedProfile?.targetApplication?.packageName ?: CHATGPT_PACKAGE_NAME
        permissionSnapshotFlow.value = systemInspector.inspect(targetPkg)
    }

    fun dismissError() {
        bannerErrorFlow.value = null
        viewModelScope.launch {
            repository.updateRuntimeState { it.copy(lastError = null) }
        }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            repository.selectProfile(profileId)
            refreshSystemPermissions()
        }
    }

    fun restoreDefaultProfiles() {
        viewModelScope.launch {
            repository.restoreDefaultProfiles()
            refreshSystemPermissions()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun onStartClicked() {
        refreshSystemPermissions()
        val state = uiState.value
        val profile = state.selectedProfile ?: return
        bannerErrorFlow.value = null

        if (!profile.isEnabled) {
            bannerErrorFlow.value = "Profile \"${profile.name}\" is currently disabled. Enable it in Automations before starting."
            return
        }

        if (!state.permissionSnapshot.isTargetAppInstalled) {
            bannerErrorFlow.value = "Target app (${profile.targetApplication.displayName} / ${profile.targetApplication.packageName}) is not installed."
            viewModelScope.launch {
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = System.currentTimeMillis(),
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        outcome = ExecutionOutcome.TARGET_UNAVAILABLE,
                        message = "Start blocked: ${profile.targetApplication.displayName} is not installed."
                    )
                )
            }
            return
        }

        if (!state.accessibilityDisclosureAccepted) {
            showDisclosureDialogFlow.value = true
            return
        }

        if (!state.permissionSnapshot.isAccessibilityServiceEnabled) {
            bannerErrorFlow.value = "Accessibility permission is disabled. Enable MacroFlow in Android Accessibility Settings before live text dispatch (Stage 4+)."
            viewModelScope.launch {
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = System.currentTimeMillis(),
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        outcome = ExecutionOutcome.PERMISSION_MISSING,
                        message = "Accessibility permission required before starting live automation."
                    )
                )
            }
            return
        }

        showStartDialogFlow.value = true
    }

    fun acceptDisclosureAndProceed() {
        viewModelScope.launch {
            repository.setAccessibilityDisclosureAccepted(true)
            showDisclosureDialogFlow.value = false
            onStartClicked()
        }
    }

    fun dismissDialogs() {
        showDisclosureDialogFlow.value = false
        showStartDialogFlow.value = false
    }

    fun confirmStartAutomation() {
        val profile = uiState.value.selectedProfile ?: return
        showStartDialogFlow.value = false
        viewModelScope.launch {
            scheduler.startAutomation(profile)
        }
    }

    fun pauseAutomation() {
        viewModelScope.launch {
            scheduler.pauseAutomation()
        }
    }

    fun resumeAutomation() {
        viewModelScope.launch {
            scheduler.resumeAutomation()
        }
    }

    fun stopAutomation() {
        viewModelScope.launch {
            scheduler.stopAutomation(isEmergency = false)
        }
    }

    fun emergencyStop() {
        bannerErrorFlow.value = null
        showStartDialogFlow.value = false
        viewModelScope.launch {
            scheduler.stopAutomation(isEmergency = true)
        }
    }

    private fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    private data class ClockSample(val wallMs: Long, val elapsedMs: Long)

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    companion object {
        fun provideFactory(
            repository: AutomationRepository,
            systemInspector: AndroidSystemInspector,
            scheduler: AutomationSchedulerContract
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DashboardViewModel(repository, systemInspector, scheduler) as T
            }
        }
    }
}
