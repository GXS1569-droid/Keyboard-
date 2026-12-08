package com.macroflow.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class IntervalUnit(val label: String, val multiplierSeconds: Long) {
    SECONDS("sec", 1L),
    MINUTES("min", 60L),
    HOURS("hr", 3600L);

    fun toMillis(amount: Long): Long = amount.coerceAtLeast(0L) * multiplierSeconds * 1000L
}

@Serializable
enum class AutomationStatus(val displayLabel: String) {
    IDLE("Idle"),
    RUNNING("Running"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    COMPLETED("Completed"),
    ERROR("Error")
}

@Serializable
enum class ExecutionOutcome {
    SUCCESS,
    PAUSED_BY_USER,
    STOPPED_BY_USER,
    EMERGENCY_STOPPED,
    PERMISSION_MISSING,
    TARGET_UNAVAILABLE,
    FIELD_NOT_FOUND,
    STAGE_PENDING,
    CANCELLED,
    UNCERTAIN_INTERRUPTED,
    COMPLETED,
    FAILED
}

@Serializable
data class TargetApplication(
    val packageName: String,
    val displayName: String,
    val isChatGptDefault: Boolean = false
)

@Serializable
data class ActiveTimeWindow(
    val enabled: Boolean = false,
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 18,
    val endMinute: Int = 0
) {
    fun formatWindow(): String {
        val sh = startHour.toString().padStart(2, '0')
        val sm = startMinute.toString().padStart(2, '0')
        val eh = endHour.toString().padStart(2, '0')
        val em = endMinute.toString().padStart(2, '0')
        return "$sh:$sm – $eh:$em"
    }
}

@Serializable
data class AutomationBehavior(
    val pasteAutomatically: Boolean = true,
    val pressEnterAfterPaste: Boolean = true,
    val repeatAutomatically: Boolean = true,
    val pauseBetweenExecutionsSeconds: Int = 0,
    val stopWhenTargetUnreachable: Boolean = true
)

@Serializable
data class AutomationSchedule(
    val initialDelayAmount: Long = 30L,
    val initialDelayUnit: IntervalUnit = IntervalUnit.MINUTES,
    val repeatIntervalAmount: Long = 30L,
    val repeatIntervalUnit: IntervalUnit = IntervalUnit.MINUTES,
    val maxRepetitions: Int? = 6, // null = unlimited
    val activeWindow: ActiveTimeWindow = ActiveTimeWindow()
) {
    fun initialDelayMillis(): Long = initialDelayUnit.toMillis(initialDelayAmount)
    fun repeatIntervalMillis(): Long = repeatIntervalUnit.toMillis(repeatIntervalAmount)
}

@Serializable
data class AutomationProfile(
    val id: String,
    val name: String,
    val textToPaste: String,
    val targetApplication: TargetApplication,
    val schedule: AutomationSchedule,
    val autoSubmit: Boolean = true,
    val isEnabled: Boolean = true,
    val behavior: AutomationBehavior = AutomationBehavior(pressEnterAfterPaste = autoSubmit)
)

@Serializable
data class AutomationExecution(
    val id: String,
    val timestampEpochMs: Long,
    val profileId: String,
    val profileName: String,
    val targetPackageName: String,
    val outcome: ExecutionOutcome,
    val message: String
)

@Serializable
data class RuntimeAutomationState(
    val status: AutomationStatus = AutomationStatus.IDLE,
    val selectedProfileId: String = DEFAULT_CHATGPT_PROFILE_ID,
    val nextExecutionEpochMs: Long? = null,
    val nextExecutionElapsedMs: Long? = null,
    val bootCountSnapshot: Int? = null,
    val remainingMillisOnPause: Long? = null,
    val completedRepetitions: Int = 0,
    val remainingRepetitions: Int? = null,
    val isInitialExecutionPending: Boolean = true,
    val inFlightExecutionId: String? = null,
    val lastExecutionEpochMs: Long? = null,
    val lastExecutionResultSummary: String? = null,
    val lastError: String? = null
)

data class SystemPermissionSnapshot(
    val isTargetAppInstalled: Boolean,
    val isAccessibilityServiceEnabled: Boolean,
    val isCustomKeyboardEnabled: Boolean,
    val isCustomKeyboardSelected: Boolean,
    val areNotificationsAllowed: Boolean
)

enum class MacroFlowDestination(val route: String, val label: String) {
    DASHBOARD("dashboard", "Dashboard"),
    AUTOMATIONS("automations", "Automations"),
    KEYBOARD("keyboard", "Keyboard"),
    HISTORY("history", "History"),
    SETTINGS("settings", "Settings")
}

const val CHATGPT_PACKAGE_NAME = "com.openai.chatgpt"
const val DEFAULT_CHATGPT_PROFILE_ID = "profile-chatgpt-continue"
