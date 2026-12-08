package com.macroflow.core.automation

import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionResult

data class ExecutionRequest(
    val executionId: String,
    val profile: AutomationProfile,
    val repetitionNumber: Int,
    val requestedAtEpochMs: Long
)

sealed interface ExecutionResult {
    data class Success(
        val message: String,
        val insertionResult: InsertionResult = InsertionResult.NOT_REQUESTED,
        val submissionResult: SubmissionResult = SubmissionResult.NOT_REQUESTED
    ) : ExecutionResult

    data class Failure(
        val outcome: ExecutionOutcome,
        val errorMessage: String,
        val uncertain: Boolean = false,
        val insertionResult: InsertionResult = InsertionResult.NOT_REQUESTED,
        val submissionResult: SubmissionResult = SubmissionResult.NOT_REQUESTED,
        val failureReason: String = errorMessage
    ) : ExecutionResult

    data class Cancelled(
        val reason: String,
        val insertionResult: InsertionResult = InsertionResult.NOT_REQUESTED,
        val submissionResult: SubmissionResult = SubmissionResult.NOT_REQUESTED
    ) : ExecutionResult
}

/**
 * Execution boundary invoked by AutomationSchedulerEngine when a scheduled deadline fires.
 */
interface AutomationExecutor {
    suspend fun execute(request: ExecutionRequest): ExecutionResult
}

/**
 * Fallback/test executor when Accessibility automation is not wired.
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
            errorMessage = "Schedule fired at repetition #${request.repetitionNumber}. Accessibility text-field dispatch for ${request.profile.targetApplication.displayName} is not active.",
            uncertain = false
        )
    }
}
