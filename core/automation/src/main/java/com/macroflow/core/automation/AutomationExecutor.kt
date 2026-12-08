package com.macroflow.core.automation

import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.ExecutionOutcome

data class ExecutionRequest(
    val executionId: String,
    val profile: AutomationProfile,
    val repetitionNumber: Int,
    val requestedAtEpochMs: Long
)

sealed interface ExecutionResult {
    data class Success(val message: String) : ExecutionResult

    data class Failure(
        val outcome: ExecutionOutcome,
        val errorMessage: String,
        val uncertain: Boolean = false
    ) : ExecutionResult

    data class Cancelled(val reason: String) : ExecutionResult
}

/**
 * Execution boundary invoked by AutomationSchedulerEngine when a scheduled deadline fires.
 * Stage 3 keeps UI automation decoupled behind this interface; Stages 4-5 provide the
 * AccessibilityService implementation.
 */
interface AutomationExecutor {
    suspend fun execute(request: ExecutionRequest): ExecutionResult
}

/**
 * Honest Stage 3 executor: validates target readiness without touching another app's UI
 * and reports that Stage 4-5 Accessibility integration is not yet active.
 */
class Stage3PendingExecutor(
    private val isTargetAvailable: (String) -> Boolean
) : AutomationExecutor {
    override suspend fun execute(request: ExecutionRequest): ExecutionResult {
        if (!isTargetAvailable(request.profile.targetApplication.packageName)) {
            return ExecutionResult.Failure(
                outcome = ExecutionOutcome.TARGET_UNAVAILABLE,
                errorMessage = "Target app (${request.profile.targetApplication.displayName}) is unavailable.",
                uncertain = false
            )
        }
        return ExecutionResult.Failure(
            outcome = ExecutionOutcome.STAGE_PENDING,
            errorMessage = "Schedule fired at repetition #${request.repetitionNumber}. Accessibility text-field dispatch for ${request.profile.targetApplication.displayName} is implemented in Stages 4–5.",
            uncertain = false
        )
    }
}
