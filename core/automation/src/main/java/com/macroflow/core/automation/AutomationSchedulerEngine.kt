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
import java.util.TimeZone
import java.util.UUID

/**
 * Single authoritative coordinator for MacroFlow's timed automation lifecycle.
 * Uses monotonic elapsedRealtime() for accurate elapsed timing while running,
 * Mutex + inFlightExecutionId to prevent duplicate or overlapping executions,
 * and persists every state transition to AutomationRepository.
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

    suspend fun start(profile: AutomationProfile): Boolean = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.status == AutomationStatus.RUNNING || current.status == AutomationStatus.PAUSED) {
            if (current.selectedProfileId == profile.id) {
                return false // Prevent multiple active schedulers for same profile
            }
        }

        when (val validation = ScheduleCalculator.validateSchedule(profile)) {
            is ScheduleValidation.Invalid -> {
                val now = timeProvider.wallClockMs()
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        lastError = validation.reason
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = now,
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        outcome = ExecutionOutcome.FAILED,
                        message = validation.reason
                    )
                )
                return false
            }
            ScheduleValidation.Valid -> Unit
        }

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
                lastError = null
            )
        }

        launchSchedulerLoop(profile.id)
        return true
    }

    suspend fun pause() = stateMutex.withLock {
        val current = repository.currentRuntimeState()
        if (current.status != AutomationStatus.RUNNING) return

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
                profileId = current.selectedProfileId,
                profileName = profile?.name ?: "Active Profile",
                targetPackageName = profile?.targetApplication?.packageName ?: "",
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
                lastError = null
            )
        }

        launchSchedulerLoop(profile.id)
    }

    suspend fun stop(isEmergency: Boolean = false) = stateMutex.withLock {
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
                inFlightExecutionId = null
            )
        }

        repository.appendHistory(
            AutomationExecution(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = nowWall,
                profileId = current.selectedProfileId,
                profileName = profile?.name ?: "Active Profile",
                targetPackageName = profile?.targetApplication?.packageName ?: "",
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
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        nextExecutionEpochMs = null,
                        nextExecutionElapsedMs = null,
                        inFlightExecutionId = null,
                        lastExecutionResultSummary = "Halted after uncertain interruption",
                        lastError = decision.reason
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = UUID.randomUUID().toString(),
                        timestampEpochMs = nowWall,
                        profileId = current.selectedProfileId,
                        profileName = profile?.name ?: "Active Profile",
                        targetPackageName = profile?.targetApplication?.packageName ?: "",
                        outcome = ExecutionOutcome.UNCERTAIN_INTERRUPTED,
                        message = decision.reason
                    )
                )
            }
            is RecoveryDecision.ResumeRunning -> {
                repository.updateRuntimeState {
                    it.copy(
                        nextExecutionEpochMs = decision.nextExecutionEpochMs,
                        nextExecutionElapsedMs = decision.nextExecutionElapsedMs,
                        bootCountSnapshot = timeProvider.bootCount()
                    )
                }
                if (profile != null) {
                    launchSchedulerLoop(profile.id)
                }
            }
        }
        return decision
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
        if (state.inFlightExecutionId != null) {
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
        val nowWall = timeProvider.wallClockMs()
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
                    requestedAtEpochMs = nowWall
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
                            lastError = null
                        )
                    }
                    repository.appendHistory(
                        AutomationExecution(
                            id = executionId,
                            timestampEpochMs = postWall,
                            profileId = profile.id,
                            profileName = profile.name,
                            targetPackageName = profile.targetApplication.packageName,
                            outcome = ExecutionOutcome.SUCCESS,
                            message = "${result.message} (Schedule completed)"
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
                            lastError = null
                        )
                    }
                    repository.appendHistory(
                        AutomationExecution(
                            id = executionId,
                            timestampEpochMs = postWall,
                            profileId = profile.id,
                            profileName = profile.name,
                            targetPackageName = profile.targetApplication.packageName,
                            outcome = ExecutionOutcome.SUCCESS,
                            message = result.message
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
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        outcome = ExecutionOutcome.CANCELLED,
                        message = result.reason
                    )
                )
                false
            }
            is ExecutionResult.Failure -> {
                // Never automatically repeat after an uncertain or failed execution
                repository.updateRuntimeState {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        nextExecutionEpochMs = null,
                        nextExecutionElapsedMs = null,
                        inFlightExecutionId = null,
                        lastExecutionEpochMs = postWall,
                        lastExecutionResultSummary = result.errorMessage,
                        lastError = result.errorMessage
                    )
                }
                repository.appendHistory(
                    AutomationExecution(
                        id = executionId,
                        timestampEpochMs = postWall,
                        profileId = profile.id,
                        profileName = profile.name,
                        targetPackageName = profile.targetApplication.packageName,
                        outcome = result.outcome,
                        message = result.errorMessage
                    )
                )
                false
            }
        }
    }
}
