package com.macroflow.core.accessibility

/**
 * Module boundary for semantic Android AccessibilityService text-field resolution and dispatch.
 * Stages 4-5 will implement AccessibilityNodeInfo traversal, target-package verification,
 * ACTION_SET_TEXT / paste fallback, and Send button invocation here.
 */
sealed interface NodeDispatchResult {
    data object Success : NodeDispatchResult
    data class TargetPackageMismatch(val actualPackage: String?) : NodeDispatchResult
    data object InputFieldNotFound : NodeDispatchResult
    data object SendButtonNotFound : NodeDispatchResult
}

interface AccessibilityDispatcherContract {
    fun isServiceConnected(): Boolean
}
