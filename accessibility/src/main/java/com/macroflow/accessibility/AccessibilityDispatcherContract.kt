package com.macroflow.accessibility

/**
 * Contract for Stage 4–5 AccessibilityNodeInfo-based target app inspection & text dispatch.
 * Never performs blind coordinate tapping; strictly verifies target package and editable node focus.
 */
sealed interface DispatchResult {
    data object Success : DispatchResult
    data class StoppedSafely(val reason: String) : DispatchResult
    data class PermissionRequired(val message: String) : DispatchResult
}

interface AccessibilityDispatcherContract {
    fun dispatchTextToTarget(
        targetPackageName: String,
        textToPaste: String,
        autoSubmit: Boolean
    ): DispatchResult
}
