package com.macroflow.core.automation

import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.RuntimeAutomationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections
import java.util.TimeZone
import java.util.UUID

/**
 * Single authoritative coordinator for MacroFlow's timed automation lifecycle.
 * Uses monotonic elapsedRealtime() for accurate elapsed timing while running,
 * Mutex + inFlightExecutionId + processedIds to prevent duplicate or overlapping executions,
 * halts safely on uncertain submission/interruption until confirmed by the user,
 * and persists every state transition and history metric to AutomationRepository.
 */
class AutomationSchedulerEngine(
    private val repository: AutomationRepository,
    private val executor: AutomationExecutor,
    private val timeProvider: TimeProvider,
    private val scope: CoroutineScope,
    private val timeZone: TimeZone = TimeZone.getDefault()
) {
    private val stateMutex = Mutex()
    private var loopJob: Job? = null
    private val seenExecutionIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    @Volatile
    private var cancellationFlag: Boolean = false

    fun isCancellationRequested(): Boolean = cancellationFlag

    suspend fun start(profile: AutomationProfile): Boolean = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.status == AutomationStatus.RUNNING || current.status == AutomationStatus.PAUSED) {
            if (current.selectedProfileId == profile.id) {
                return false
            }
        }

        when (val validation = ScheduleCalculator.validateSchedule(profile)) {
            is ScheduleValidation.Invalid -> {
                val now = timeProvider.wallClockMs()
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        lastError = validation.reason,
                        lastFailureReason = validation.reason,
                        failedExecutionsCount = it.failedExecutionsCount + 1
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = now,
                        scheduledTimestampEpochMs = now,
                        durationMs = 0L,
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        targetAppName = profile.targetApplication.displayName,
                        outcome = ExecutionOutcome.FAILED,
                        message = validation.reason,
                        failureReason = validation.reason,
                        recoveryHint = RecoveryAdviceMapper.adviceFor(ExecutionOutcome.FAILED, validation.reason)
                    )
                )
                return false
            }
            ScheduleValidation.Valid -> Unit
        }

        cancellationFlag = false
        loopJob?.cancel()

        val nowWall = timeProvider.wallClockMs()
        val nowElapsed = timeProvider.elapsedRealtimeMs()
        val initialDelay = ScheduleCalculator.computeInitialDelayMs(profile)
        val targetWall = ScheduleCalculator.adjustForActiveWindow(
            candidateEpochMs = nowWall + initialDelay,
            window = profile.schedule.activeWindow,
            timeZone = timeZone
        )
        val effectiveDelay = (targetWall - nowWall).coerceAtLeast(0L)
        val targetElapsed = nowElapsed + effectiveDelay

        val remainingReps = ScheduleCalculator.computeRemainingRepetitions(
            maxRepetitions = profile.schedule.maxRepetitions,
            completedRepetitions = 0
        )

        repository.updateRuntimeState {
            RuntimeAutomationState(
                status = AutomationStatus.RUNNING,
                selectedProfileId = profile.id,
                nextExecutionEpochMs = targetWall,
                nextExecutionElapsedMs = targetElapsed,
                bootCountSnapshot = timeProvider.bootCount(),
                remainingMillisOnPause = null,
                completedRepetitions = 0,
                remainingRepetitions = remainingReps,
                isInitialExecutionPending = true,
                inFlightExecutionId = null,
                lastExecutionEpochMs = it.lastExecutionEpochMs,
                lastExecutionResultSummary = it.lastExecutionResultSummary,
                lastError = null,
                successfulExecutionsCount = it.successfulExecutionsCount,
                failedExecutionsCount = it.failedExecutionsCount,
                lastSuccessfulEpochMs = it.lastSuccessfulEpochMs,
                lastSuccessfulSummary = it.lastSuccessfulSummary,
                lastFailureReason = null,
                pendingRecoveryConfirmationReason = null
            )
        }

        launchSchedulerLoop(profile.id)
        return true
    }

    suspend fun pause() = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.status != AutomationStatus.RUNNING) return

        cancellationFlag = true
        loopJob?.cancel()
        loopJob = null

        val nowElapsed = timeProvider.elapsedRealtimeMs()
        val nowWall = timeProvider.wallClockMs()
        val remaining = current.nextExecutionElapsedMs?.let { (it - nowElapsed).coerceAtLeast(0L) }
            ?: current.nextExecutionEpochMs?.let { (it - nowWall).coerceAtLeast(0L) }
            ?: 0L

        val profile = repository.currentProfiles().firstOrNull { it.id == current.selectedProfileId }

        repository.updateRuntimeState {
            it.copy(
                status = AutomationStatus.PAUSED,
                nextExecutionEpochMs = null,
                nextExecutionElapsedMs = null,
                remainingMillisOnPause = remaining,
                inFlightExecutionId = null
            )
        }

        repository.appendHistory(
            AutomationExecution(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = nowWall,
                scheduledTimestampEpochMs = current.nextExecutionEpochMs,
                durationMs = 0L,
                profileId = current.selectedProfileId,
                profileName = profile?.name ?: "Active Profile",
                targetPackageName = profile?.targetApplication?.packageName ?: "",
                targetAppName = profile?.targetApplication?.displayName ?: "",
                outcome = ExecutionOutcome.PAUSED_BY_USER,
                message = "Automation paused with ${remaining / 1000L}s remaining."
            )
        )
    }

    suspend fun resume() = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.status != AutomationStatus.PAUSED) return

        val profile = repository.currentProfiles().firstOrNull { it.id == current.selectedProfileId }
            ?: return

        cancellationFlag = false
        val nowWall = timeProvider.wallClockMs()
        val nowElapsed = timeProvider.elapsedRealtimeMs()
        val remaining = (current.remainingMillisOnPause ?: ScheduleCalculator.computeRepeatDelayMs(profile))
            .coerceAtLeast(0L)

        val targetWall = ScheduleCalculator.adjustForActiveWindow(
            candidateEpochMs = nowWall + remaining,
            window = profile.schedule.activeWindow,
            timeZone = timeZone
        )
        val effectiveRemaining = (targetWall - nowWall).coerceAtLeast(0L)

        repository.updateRuntimeState {
            it.copy(
                status = AutomationStatus.RUNNING,
                nextExecutionEpochMs = targetWall,
                nextExecutionElapsedMs = nowElapsed + effectiveRemaining,
                bootCountSnapshot = timeProvider.bootCount(),
                remainingMillisOnPause = null,
                lastError = null,
                pendingRecoveryConfirmationReason = null
            )
        }

        launchSchedulerLoop(profile.id)
    }

    suspend fun stop(isEmergency: Boolean = false) = stateMutex.withLock {
        cancellationFlag = true
        loopJob?.cancel()
        loopJob = null

        val current = repository.currentRuntimeState()
        val nowWall = timeProvider.wallClockMs()
        val profile = repository.currentProfiles().firstOrNull { it.id == current.selectedProfileId }

        repository.updateRuntimeState {
            it.copy(
                status = AutomationStatus.STOPPED,
                nextExecutionEpochMs = null,
                nextExecutionElapsedMs = null,
                remainingMillisOnPause = null,
                inFlightExecutionId = null,
                pendingRecoveryConfirmationReason = null
            )
        }

        repository.appendHistory(
            AutomationExecution(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = nowWall,
                scheduledTimestampEpochMs = current.nextExecutionEpochMs,
                durationMs = 0L,
                profileId = current.selectedProfileId,
                profileName = profile?.name ?: "Active Profile",
                targetPackageName = profile?.targetApplication?.packageName ?: "",
                targetAppName = profile?.targetApplication?.displayName ?: "",
                outcome = if (isEmergency) ExecutionOutcome.EMERGENCY_STOPPED else ExecutionOutcome.STOPPED_BY_USER,
                message = if (isEmergency) "Emergency stop activated. Schedule cleared." else "Automation stopped by user."
            )
        )
    }

    suspend fun recoverAfterProcessOrBoot(): RecoveryDecision = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        val profiles = repository.currentProfiles()
        val profile = profiles.firstOrNull { it.id == current.selectedProfileId }
        val nowWall = timeProvider.wallClockMs()
        val nowElapsed = timeProvider.elapsedRealtimeMs()

        val decision = ScheduleCalculator.evaluateRecovery(
            state = current,
            profile = profile,
            nowEpochMs = nowWall,
            nowElapsedMs = nowElapsed,
            currentBootCount = timeProvider.bootCount()
        )

        when (decision) {
            RecoveryDecision.NoOp -> Unit
            is RecoveryDecision.HaltUncertain -> {
                val hint = RecoveryAdviceMapper.adviceFor(ExecutionOutcome.UNCERTAIN_INTERRUPTED, decision.reason)
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        nextExecutionEpochMs = null,
                        nextExecutionElapsedMs = null,
                        inFlightExecutionId = null,
                        lastExecutionResultSummary = "Halted after uncertain interruption",
                        lastError = decision.reason,
                        lastFailureReason = decision.reason,
                        failedExecutionsCount = it.failedExecutionsCount + 1,
                        pendingRecoveryConfirmationReason = decision.reason
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = nowWall,
                        scheduledTimestampEpochMs = current.nextExecutionEpochMs,
                        durationMs = 0L,
                        profileId = current.selectedProfileId,
                        profileName = profile?.name ?: "Active Profile",
                        targetPackageName = profile?.targetApplication?.packageName ?: "",
                        targetAppName = profile?.targetApplication?.displayName ?: "",
                        outcome = ExecutionOutcome.UNCERTAIN_INTERRUPTED,
                        message = decision.reason,
                        failureReason = decision.reason,
                        recoveryHint = hint
                    )
                )
            }
            is RecoveryDecision.ResumeRunning -> {
                cancellationFlag = false
                repository.updateRuntimeState {
                    it.copy(
                        nextExecutionEpochMs = decision.nextExecutionEpochMs,
                        nextExecutionElapsedMs = decision.nextExecutionElapsedMs,
                        bootCountSnapshot = timeProvider.bootCount(),
                        pendingRecoveryConfirmationReason = null
                    )
                }
                if (profile != null) {
                    launchSchedulerLoop(profile.id)
                }
            }
        }
        return decision
    }

    /**
     * Explicit user confirmation to continue scheduling after an uncertain interruption/submission.
     */
    suspend fun confirmRecoveryAndResume(): Boolean = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.pendingRecoveryConfirmationReason == null && current.status != AutomationStatus.ERROR) {
            return false
        }
        val profile = repository.currentProfiles().firstOrNull { it.id == current.selectedProfileId }
            ?: return false

        val maxReps = profile.schedule.maxRepetitions
        if (maxReps != null && current.completedRepetitions >= maxReps) {
            repository.updateRuntimeState {
                it.copy(
                    status = AutomationStatus.COMPLETED,
                    pendingRecoveryConfirmationReason = null,
                    lastError = null
                )
            }
            return false
        }

        cancellationFlag = false
        val nowWall = timeProvider.wallClockMs()
        val nowElapsed = timeProvider.elapsedRealtimeMs()
        val delayMs = if (current.isInitialExecutionPending) {
            ScheduleCalculator.computeInitialDelayMs(profile)
        } else {
            ScheduleCalculator.computeRepeatDelayMs(profile)
        }
        val nextWall = ScheduleCalculator.adjustForActiveWindow(
            candidateEpochMs = nowWall + delayMs,
            window = profile.schedule.activeWindow,
            timeZone = timeZone
        )
        val delta = (nextWall - nowWall).coerceAtLeast(0L)

        repository.updateRuntimeState {
            it.copy(
                status = AutomationStatus.RUNNING,
                nextExecutionEpochMs = nextWall,
                nextExecutionElapsedMs = nowElapsed + delta,
                bootCountSnapshot = timeProvider.bootCount(),
                inFlightExecutionId = null,
                lastError = null,
                lastFailureReason = null,
                pendingRecoveryConfirmationReason = null
            )
        }
        launchSchedulerLoop(profile.id)
        return true
    }

    suspend fun dismissRecoveryAndReset() = stateMutex.withLock {
        cancellationFlag = true
        loopJob?.cancel()
        loopJob = null
        repository.updateRuntimeState {
            it.copy(
                status = AutomationStatus.STOPPED,
                nextExecutionEpochMs = null,
                nextExecutionElapsedMs = null,
                inFlightExecutionId = null,
                pendingRecoveryConfirmationReason = null
            )
        }
    }

    private fun launchSchedulerLoop(expectedProfileId: String) {
        loopJob?.cancel()
        loopJob = scope.launch {
            try {
                while (true) {
                    val snapshot = repository.currentRuntimeState()
                    if (snapshot.status != AutomationStatus.RUNNING ||
                        snapshot.selectedProfileId != expectedProfileId
                    ) {
                        break
                    }

                    val targetElapsed = snapshot.nextExecutionElapsedMs ?: break
                    val remaining = targetElapsed - timeProvider.elapsedRealtimeMs()
                    if (remaining > 0L) {
                        delay(remaining)
                    }

                    val shouldContinue = executeScheduledTick(expectedProfileId)
                    if (!shouldContinue) break
                }
            } catch (_: CancellationException) {
                // Normal pause/stop cancellation
            }
        }
    }

    private suspend fun executeScheduledTick(expectedProfileId: String): Boolean = stateMutex.withLock {
        val state = repository.currentRuntimeState()
        if (state.status != AutomationStatus.RUNNING || state.selectedProfileId != expectedProfileId) {
            return false
        }

        // Prevent overlapping/duplicate execution
        if (state.inFlightExecutionId != null || cancellationFlag) {
            return false
        }

        val profile = repository.currentProfiles().firstOrNull { it.id == expectedProfileId }
        if (profile == null || !profile.isEnabled) {
            repository.updateRuntimeState {
                it.copy(
                    status = AutomationStatus.STOPPED,
                    nextExecutionEpochMs = null,
                    nextExecutionElapsedMs = null,
                    lastError = "Active profile became unavailable or disabled."
                )
            }
            return false
        }

        val maxReps = profile.schedule.maxRepetitions
        if (maxReps != null && state.completedRepetitions >= maxReps) {
            repository.updateRuntimeState {
                it.copy(
                    status = AutomationStatus.COMPLETED,
                    nextExecutionEpochMs = null,
                    nextExecutionElapsedMs = null,
                    remainingRepetitions = 0
                )
            }
            return false
        }

        val executionId = UUID.randomUUID().toString()
        if (!seenExecutionIds.add(executionId)) {
            return false
        }

        val startWall = timeProvider.wallClockMs()
        val startElapsed = timeProvider.elapsedRealtimeMs()
        val scheduledEpochMs = state.nextExecutionEpochMs
        val nextRepetitionNumber = state.completedRepetitions + 1

        // Persist inFlightExecutionId BEFORE dispatching so crashes never auto-repeat
        repository.updateRuntimeState {
            it.copy(inFlightExecutionId = executionId)
        }

        val result = try {
            executor.execute(
                ExecutionRequest(
                    executionId = executionId,
                    profile = profile,
                    repetitionNumber = nextRepetitionNumber,
                    requestedAtEpochMs = startWall
                )
            )
        } catch (ce: CancellationException) {
            repository.updateRuntimeState { it.copy(inFlightExecutionId = null) }
            throw ce
        } catch (t: Throwable) {
            ExecutionResult.Failure(
                outcome = ExecutionOutcome.FAILED,
                errorMessage = t.localizedMessage ?: "Unexpected execution error",
                uncertain = true
            )
        }

        val postWall = timeProvider.wallClockMs()
        val postElapsed = timeProvider.elapsedRealtimeMs()
        val durationMs = (postElapsed - startElapsed).coerceAtLeast(0L)

        // If user paused or stopped while execution was dispatching, avoid scheduling next run
        if (cancellationFlag) {
            repository.updateRuntimeState {
                it.copy(
                    inFlightExecutionId = null,
                    lastExecutionEpochMs = postWall
                )
            }
            return false
        }

        return when (result) {
            is ExecutionResult.Success -> {
                val updatedCompleted = state.completedRepetitions + 1
                val updatedRemaining = ScheduleCalculator.computeRemainingRepetitions(maxReps, updatedCompleted)
                val reachedLimit = maxReps != null && updatedCompleted >= maxReps
                val shouldRepeat = profile.behavior.repeatAutomatically && !reachedLimit

                if (!shouldRepeat) {
                    repository.updateRuntimeState {
                        it.copy(
                            status = AutomationStatus.COMPLETED,
                            nextExecutionEpochMs = null,
                            nextExecutionElapsedMs = null,
                            completedRepetitions = updatedCompleted,
                            remainingRepetitions = updatedRemaining,
                            isInitialExecutionPending = false,
                            inFlightExecutionId = null,
                            lastExecutionEpochMs = postWall,
                            lastExecutionResultSummary = result.message,
                            lastError = null,
                            successfulExecutionsCount = it.successfulExecutionsCount + 1,
                            lastSuccessfulEpochMs = postWall,
                            lastSuccessfulSummary = result.message,
                            lastFailureReason = null,
                            pendingRecoveryConfirmationReason = null
                        )
                    }
                    repository.appendHistory(
                        AutomationExecution(
                            id = executionId,
                            timestampEpochMs = postWall,
                            scheduledTimestampEpochMs = scheduledEpochMs,
                            durationMs = durationMs,
                            profileId = profile.id,
                            profileName = profile.name,
                            targetPackageName = profile.targetApplication.packageName,
                            targetAppName = profile.targetApplication.displayName,
                            outcome = ExecutionOutcome.SUCCESS,
                            message = "${result.message} (Schedule completed)",
                            insertionResult = result.insertionResult,
                            submissionResult = result.submissionResult
                        )
                    )
                    false
                } else {
                    val repeatDelay = ScheduleCalculator.computeRepeatDelayMs(profile)
                    val nextWall = ScheduleCalculator.adjustForActiveWindow(
                        candidateEpochMs = postWall + repeatDelay,
                        window = profile.schedule.activeWindow,
                        timeZone = timeZone
                    )
                    val nextElapsed = postElapsed + (nextWall - postWall).coerceAtLeast(0L)
                    repository.updateRuntimeState {
                        it.copy(
                            status = AutomationStatus.RUNNING,
                            nextExecutionEpochMs = nextWall,
                            nextExecutionElapsedMs = nextElapsed,
                            bootCountSnapshot = timeProvider.bootCount(),
                            completedRepetitions = updatedCompleted,
                            remainingRepetitions = updatedRemaining,
                            isInitialExecutionPending = false,
                            inFlightExecutionId = null,
                            lastExecutionEpochMs = postWall,
                            lastExecutionResultSummary = result.message,
                            lastError = null,
                            successfulExecutionsCount = it.successfulExecutionsCount + 1,
                            lastSuccessfulEpochMs = postWall,
                            lastSuccessfulSummary = result.message,
                            lastFailureReason = null,
                            pendingRecoveryConfirmationReason = null
                        )
                    }
                    repository.appendHistory(
                        AutomationExecution(
                            id = executionId,
                            timestampEpochMs = postWall,
                            scheduledTimestampEpochMs = scheduledEpochMs,
                            durationMs = durationMs,
                            profileId = profile.id,
                            profileName = profile.name,
                            targetPackageName = profile.targetApplication.packageName,
                            targetAppName = profile.targetApplication.displayName,
                            outcome = ExecutionOutcome.SUCCESS,
                            message = result.message,
                            insertionResult = result.insertionResult,
                            submissionResult = result.submissionResult
                        )
                    )
                    true
                }
            }
            is ExecutionResult.Cancelled -> {
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.STOPPED,
                        nextExecutionEpochMs = null,
                        nextExecutionElapsedMs = null,
                        inFlightExecutionId = null,
                        lastExecutionEpochMs = postWall,
                        lastExecutionResultSummary = result.reason
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = executionId,
                        timestampEpochMs = postWall,
                        scheduledTimestampEpochMs = scheduledEpochMs,
                        durationMs = durationMs,
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        targetAppName = profile.targetApplication.displayName,
                        outcome = ExecutionOutcome.CANCELLED,
                        message = result.reason,
                        insertionResult = result.insertionResult,
                        submissionResult = result.submissionResult,
                        failureReason = result.reason
                    )
                )
                false
            }
            is ExecutionResult.Failure -> {
                // Never automatically repeat after an uncertain or failed execution
                val hint = RecoveryAdviceMapper.adviceFor(result.outcome, result.failureReason)
                val confirmationPrompt = if (result.uncertain || result.outcome == ExecutionOutcome.UNCERTAIN_SUBMISSION) {
                    result.failureReason
                } else {
                    null
                }
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        nextExecutionEpochMs = null,
                        nextExecutionElapsedMs = null,
                        inFlightExecutionId = null,
                        lastExecutionEpochMs = postWall,
                        lastExecutionResultSummary = result.errorMessage,
                        lastError = result.errorMessage,
                        lastFailureReason = result.failureReason,
                        failedExecutionsCount = it.failedExecutionsCount + 1,
                        pendingRecoveryConfirmationReason = confirmationPrompt
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = executionId,
                        timestampEpochMs = postWall,
                        scheduledTimestampEpochMs = scheduledEpochMs,
                        durationMs = durationMs,
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        targetAppName = profile.targetApplication.displayName,
                        outcome = result.outcome,
                        message = result.errorMessage,
                        insertionResult = result.insertionResult,
                        submissionResult = result.submissionResult,
                        failureReason = result.failureReason,
                        recoveryHint = hint
                    )
                )
                false
            }
        }
    }
}
