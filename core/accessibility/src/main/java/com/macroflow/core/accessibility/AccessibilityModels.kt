package com.macroflow.core.accessibility

import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionResult

/**
 * Ephemeral semantic snapshot of an accessible UI node.
 * Does NOT capture or store user conversation text for privacy.
 */
data class AccessibleNodeSnapshot(
    val nodeId: String,
    val packageName: String?,
    val className: String?,
    val hintText: String?,
    val contentDescription: String?,
    val buttonLabel: String? = null,
    val isEditable: Boolean,
    val isEnabled: Boolean,
    val isVisibleToUser: Boolean,
    val isFocusable: Boolean,
    val isFocused: Boolean,
    val isClickable: Boolean = false,
    val isPassword: Boolean,
    val boundsTop: Int,
    val boundsBottom: Int,
    val supportsFocusAction: Boolean,
    val supportsAccessibilityFocusAction: Boolean,
    val supportsSetText: Boolean = true,
    val supportsPaste: Boolean = false,
    val supportsImeEnter: Boolean = false
)

sealed interface FocusAttemptResult {
    data object Focused : FocusAttemptResult
    data class Failed(val reason: String) : FocusAttemptResult
}

sealed interface TextInsertionAttemptResult {
    data class Inserted(val method: InsertionResult) : TextInsertionAttemptResult
    data class Failed(val reason: String) : TextInsertionAttemptResult
}

sealed interface SubmissionAttemptResult {
    data class Submitted(val method: SubmissionResult) : SubmissionAttemptResult
    data class Uncertain(val reason: String) : SubmissionAttemptResult
    data class Failed(val reason: String) : SubmissionAttemptResult
}

/**
 * Abstraction over Android AccessibilityService window/node inspection, focusing,
 * text insertion, and submission so Stages 4 and 5 can be thoroughly unit tested.
 */
interface AccessibilityNodeAccessor {
    fun isServiceConnected(): Boolean
    fun currentForegroundPackage(): String?
    fun launchTargetApplication(packageName: String): Boolean
    fun inspectActiveWindowNodes(expectedPackage: String): List<AccessibleNodeSnapshot>
    fun focusNode(expectedPackage: String, nodeId: String): FocusAttemptResult
    fun insertText(
        expectedPackage: String,
        nodeId: String,
        text: String,
        preserveExistingText: Boolean
    ): TextInsertionAttemptResult
    fun submitWithEnter(expectedPackage: String, nodeId: String): SubmissionAttemptResult
    fun clickSendButton(expectedPackage: String, buttonNodeId: String): SubmissionAttemptResult
}
