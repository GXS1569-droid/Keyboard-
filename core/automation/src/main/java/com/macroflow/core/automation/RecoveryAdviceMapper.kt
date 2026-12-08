package com.macroflow.core.automation

import com.macroflow.core.model.ExecutionOutcome

object RecoveryAdviceMapper {
    fun adviceFor(outcome: ExecutionOutcome, rawReason: String? = null): String? {
        return when (outcome) {
            ExecutionOutcome.TARGET_UNAVAILABLE ->
                "Ensure the target app is installed and visible in the foreground, or enable 'Activate Target App Automatically'."
            ExecutionOutcome.PERMISSION_MISSING ->
                "Open Android Settings > Accessibility > MacroFlow and re-enable the service."
            ExecutionOutcome.FIELD_NOT_FOUND ->
                "Open the target conversation screen so the composer input field is visible and enabled, then restart."
            ExecutionOutcome.INSERTION_FAILED ->
                "The input field rejected ACTION_SET_TEXT and clipboard paste. Focus the composer manually and retry."
            ExecutionOutcome.SUBMISSION_FAILED ->
                "Text was inserted, but Send/Enter could not be triggered safely. Review the target app and try Enter-only or Send-only."
            ExecutionOutcome.UNCERTAIN_SUBMISSION ->
                "A submission action was dispatched but completion could not be verified. Check the target app before confirming recovery to avoid duplicate messages."
            ExecutionOutcome.UNCERTAIN_INTERRUPTED ->
                "MacroFlow restarted or lost power while an execution was in flight. Verify whether the last message sent before confirming recovery."
            ExecutionOutcome.FAILED ->
                rawReason ?: "Review profile schedule and system permissions, then start again."
            else -> null
        }
    }
}
