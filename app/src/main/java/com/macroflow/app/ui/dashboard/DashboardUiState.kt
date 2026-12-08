package com.macroflow.app.ui.dashboard

import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationHealthStatus
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.RuntimeAutomationState
import com.macroflow.core.model.SystemPermissionSnapshot
import com.macroflow.core.datastore.DataStoreAutomationRepository

data class DashboardUiState(
    val isLoading: Boolean = true,
    val profiles: List<AutomationProfile> = emptyList(),
    val selectedProfile: AutomationProfile? = null,
    val runtimeState: RuntimeAutomationState = RuntimeAutomationState(),
    val countdownLabel: String = "Next Execution",
    val countdownFormatted: String = "--:--:--",
    val nextExecutionClockText: String? = null,
    val remainingRepetitionsLabel: String = "--",
    val lastExecutionSummary: String? = null,
    val lastSuccessfulTimeFormatted: String? = null,
    val healthStatus: AutomationHealthStatus = AutomationHealthStatus.STANDBY,
    val schedulerServiceActive: Boolean = false,
    val recentHistory: List<AutomationExecution> = emptyList(),
    val allHistory: List<AutomationExecution> = emptyList(),
    val historyRetentionLimit: Int = DataStoreAutomationRepository.DEFAULT_RETENTION_LIMIT,
    val permissionSnapshot: SystemPermissionSnapshot = SystemPermissionSnapshot(
        isTargetAppInstalled = false,
        isAccessibilityServiceEnabled = false,
        isCustomKeyboardEnabled = false,
        isCustomKeyboardSelected = false,
        areNotificationsAllowed = false
    ),
    val accessibilityDisclosureAccepted: Boolean = false,
    val showStartConfirmationDialog: Boolean = false,
    val showAccessibilityDisclosureDialog: Boolean = false,
    val bannerErrorMessage: String? = null
) {
    val canStart: Boolean
        get() = !isLoading &&
            selectedProfile != null &&
            runtimeState.status != AutomationStatus.RUNNING &&
            runtimeState.status != AutomationStatus.PAUSED

    val canPause: Boolean
        get() = runtimeState.status == AutomationStatus.RUNNING

    val canResume: Boolean
        get() = runtimeState.status == AutomationStatus.PAUSED

    val canStop: Boolean
        get() = runtimeState.status == AutomationStatus.RUNNING ||
            runtimeState.status == AutomationStatus.PAUSED
}
