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
    INSERTION_FAILED,
    SUBMISSION_FAILED,
    UNCERTAIN_SUBMISSION,
    STAGE_PENDING,
    CANCELLED,
    UNCERTAIN_INTERRUPTED,
    COMPLETED,
    FAILED
}

@Serializable
enum class SubmissionMethod(val label: String) {
    SEND_BUTTON_OR_ENTER("Send Button or Enter"),
    SEND_BUTTON_ONLY("Send Button Only"),
    ENTER_KEY_ONLY("Enter Key Only"),
    PASTE_ONLY("Paste Only (No Submit)")
}

@Serializable
enum class InsertionResult(val label: String) {
    NOT_REQUESTED("Not requested"),
    SET_TEXT_VERIFIED("Inserted (ACTION_SET_TEXT)"),
    CLIPBOARD_PASTE_VERIFIED("Pasted (Clipboard fallback)"),
    FAILED("Insertion failed")
}

@Serializable
enum class SubmissionResult(val label: String) {
    NOT_REQUESTED("Not requested"),
    SEND_BUTTON_ACTIVATED("Submitted via Send button"),
    ENTER_KEY_SUBMITTED("Submitted via Enter action"),
    UNCERTAIN("Uncertain (requires recovery)"),
    FAILED("Submission failed")
}

enum class HistoryFilterCategory(val label: String) {
    ALL("All"),
    SUCCESSFUL("Successful"),
    FAILED("Failed"),
    UNCERTAIN("Uncertain"),
    CANCELLED("Cancelled")
}

enum class HistoryRetentionLimit(val maxEntries: Int, val label: String) {
    LIMIT_50(50, "50 entries"),
    LIMIT_100(100, "100 entries"),
    LIMIT_250(250, "250 entries"),
    LIMIT_500(500, "500 entries")
}

enum class AutomationHealthStatus(val label: String) {
    HEALTHY("Healthy"),
    ATTENTION_NEEDED("Attention Needed"),
    ERROR("Error / Recovery Needed"),
    STANDBY("Standby")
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
    val submissionMethod: SubmissionMethod = SubmissionMethod.SEND_BUTTON_OR_ENTER,
    val preserveExistingText: Boolean = true,
    val activateTargetAppBeforeEntry: Boolean = true,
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
    val behavior: AutomationBehavior = AutomationBehavior(
        pressEnterAfterPaste = autoSubmit,
        submissionMethod = if (autoSubmit) SubmissionMethod.SEND_BUTTON_OR_ENTER else SubmissionMethod.PASTE_ONLY
    )
)

@Serializable
data class AutomationExecution(
    val id: String,
    val timestampEpochMs: Long,
    val scheduledTimestampEpochMs: Long? = null,
    val durationMs: Long = 0L,
    val profileId: String,
    val profileName: String,
    val targetPackageName: String,
    val targetAppName: String = "",
    val outcome: ExecutionOutcome,
    val message: String,
    val insertionResult: InsertionResult = InsertionResult.NOT_REQUESTED,
    val submissionResult: SubmissionResult = SubmissionResult.NOT_REQUESTED,
    val failureReason: String? = null,
    val recoveryHint: String? = null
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
    val lastError: String? = null,
    val successfulExecutionsCount: Int = 0,
    val failedExecutionsCount: Int = 0,
    val lastSuccessfulEpochMs: Long? = null,
    val lastSuccessfulSummary: String? = null,
    val lastFailureReason: String? = null,
    val pendingRecoveryConfirmationReason: String? = null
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

// --- Stage 6 Keyboard Models ---

@Serializable
enum class KeyboardThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light")
}

@Serializable
enum class KeyboardMacroIcon(val label: String, val glyph: String) {
    BOLT("Action", "⚡"),
    SEND("Send", "➤"),
    CODE("Code", "{ }"),
    TERMINAL("Terminal", ">_"),
    CHAT("Chat", "💬"),
    STAR("Favorite", "★"),
    PLAY("Run", "▶"),
    REFRESH("Repeat", "↻")
}

@Serializable
data class KeyboardMacroButton(
    val id: String,
    val label: String,
    val textToInsert: String,
    val icon: KeyboardMacroIcon = KeyboardMacroIcon.BOLT,
    val pressEnterAfterInsert: Boolean = false
)

@Serializable
data class KeyboardMacroCollection(
    val id: String,
    val name: String,
    val macros: List<KeyboardMacroButton>
)

@Serializable
data class KeyboardCustomizationSettings(
    val heightPercent: Int = 100,
    val keySizeScale: Float = 1.0f,
    val keySpacingDp: Int = 4,
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.DARK,
    val keyCornerRadiusDp: Int = 8,
    val showMacroToolbar: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val soundFeedbackEnabled: Boolean = false
)

// --- Stage 8 App Customization Models ---

@Serializable
enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

@Serializable
enum class AccentColorOption(val label: String, val hexColor: Long) {
    COBALT("Electric Cobalt", 0xFF4F8CFFL),
    EMERALD("Signal Emerald", 0xFF22C55EL),
    VIOLET("Iris Violet", 0xFF8B5CF6L),
    AMBER("Amber Gold", 0xFFF59E0BL),
    CYAN("Arctic Cyan", 0xFF06B6D4L)
}

@Serializable
enum class InterfaceDensity(val label: String, val cardPaddingDp: Int, val sectionSpacingDp: Int) {
    COMPACT("Compact", 12, 10),
    COMFORTABLE("Comfortable", 16, 14),
    SPACIOUS("Spacious", 20, 18)
}

@Serializable
data class AppCustomizationSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accentColor: AccentColorOption = AccentColorOption.COBALT,
    val cardCornerRadiusDp: Int = 16,
    val interfaceDensity: InterfaceDensity = InterfaceDensity.COMFORTABLE,
    val animationsEnabled: Boolean = true,
    val reducedMotion: Boolean = false
)

const val CHATGPT_PACKAGE_NAME = "com.openai.chatgpt"
const val DEFAULT_CHATGPT_PROFILE_ID = "profile-chatgpt-continue"
const val DEFAULT_KEYBOARD_COLLECTION_ID = "collection-default-macros"
