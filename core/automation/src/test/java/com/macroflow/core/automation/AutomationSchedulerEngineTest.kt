package com.macroflow.core.automation

import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.model.AutomationBehavior
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.IntervalUnit
import com.macroflow.core.model.RuntimeAutomationState
import com.macroflow.core.model.TargetApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutomationSchedulerEngineTest {

    private class VirtualClockTimeProvider(
        private val scheduler: TestCoroutineScheduler,
        private val baseWallMs: Long = 1_000_000L,
        private val baseElapsedMs: Long = 10_000L,
        private val boot: Int? = 1
    ) : TimeProvider {
        override fun wallClockMs(): Long = baseWallMs + scheduler.currentTime
        override fun elapsedRealtimeMs(): Long = baseElapsedMs + scheduler.currentTime
        override fun bootCount(): Int? = boot
    }

    private class InMemoryRepository(initialProfiles: List<AutomationProfile>) : AutomationRepository {
        private val profilesFlow = MutableStateFlow(initialProfiles)
        private val runtimeFlow = MutableStateFlow(RuntimeAutomationState(selectedProfileId = initialProfiles.first().id))
        private val historyFlow = MutableStateFlow<List<AutomationExecution>>(emptyList())
        private val disclosureFlow = MutableStateFlow(true)

        override val profiles: Flow<List<AutomationProfile>> = profilesFlow
        override val runtimeState: Flow<RuntimeAutomationState> = runtimeFlow
        override val executionHistory: Flow<List<AutomationExecution>> = historyFlow
        override val accessibilityDisclosureAccepted: Flow<Boolean> = disclosureFlow
        override val historyRetentionLimit: Flow<Int> = MutableStateFlow(100)

        override suspend fun currentRuntimeState(): RuntimeAutomationState = runtimeFlow.value
        override suspend fun currentProfiles(): List<AutomationProfile> = profilesFlow.value
        override suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) { disclosureFlow.value = accepted }
        override suspend fun setHistoryRetentionLimit(limit: Int) {}
        override suspend fun saveProfile(profile: AutomationProfile) { profilesFlow.value = profilesFlow.value + profile }
        override suspend fun updateProfile(profile: AutomationProfile) {
            profilesFlow.value = profilesFlow.value.map { if (it.id == profile.id) profile else it }
        }
        override suspend fun duplicateProfile(profileId: String): AutomationProfile? = null
        override suspend fun setProfileEnabled(profileId: String, enabled: Boolean) {}
        override suspend fun deleteProfile(profileId: String) {}
        override suspend fun restoreDefaultProfiles() {}
        override suspend fun selectProfile(profileId: String) {
            runtimeFlow.value = runtimeFlow.value.copy(selectedProfileId = profileId)
        }
        override suspend fun updateRuntimeState(transform: (RuntimeAutomationState) -> RuntimeAutomationState) {
            runtimeFlow.value = transform(runtimeFlow.value)
        }
        override suspend fun appendHistory(entry: AutomationExecution) {
            historyFlow.value = listOf(entry) + historyFlow.value
        }
        override suspend fun clearHistory() { historyFlow.value = emptyList() }
    }

    private fun testProfile(
        initialSec: Long = 5L,
        repeatSec: Long = 10L,
        maxReps: Int? = 2
    ) = AutomationProfile(
        id = "prof-1",
        name = "Test Loop",
        textToPaste = "Continue",
        targetApplication = TargetApplication(CHATGPT_PACKAGE_NAME, "ChatGPT", true),
        schedule = AutomationSchedule(
            initialDelayAmount = initialSec,
            initialDelayUnit = IntervalUnit.SECONDS,
            repeatIntervalAmount = repeatSec,
            repeatIntervalUnit = IntervalUnit.SECONDS,
            maxRepetitions = maxReps
        ),
        autoSubmit = true,
        isEnabled = true,
        behavior = AutomationBehavior(repeatAutomatically = true)
    )

    @Test
    fun maxRepetitionLimit_executesExactCountThenCompletes() = runTest {
        val profile = testProfile(initialSec = 5L, repeatSec = 10L, maxReps = 2)
        val repo = InMemoryRepository(listOf(profile))
        val time = VirtualClockTimeProvider(testScheduler)
        var executions = 0

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    executions++
                    return ExecutionResult.Success("Executed #${request.repetitionNumber}")
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        assertTrue(engine.start(profile))
        // Duplicate start on same running profile is rejected
        assertFalse(engine.start(profile))

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(1, executions)
        assertEquals(AutomationStatus.RUNNING, repo.currentRuntimeState().status)
        assertEquals(1, repo.currentRuntimeState().remainingRepetitions)

        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(2, executions)
        assertEquals(AutomationStatus.COMPLETED, repo.currentRuntimeState().status)
        assertEquals(0, repo.currentRuntimeState().remainingRepetitions)

        // Advancing further must not fire extra executions
        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(2, executions)
    }

    @Test
    fun pauseAndResume_preservesRemainingDelay() = runTest {
        val profile = testProfile(initialSec = 10L, repeatSec = 10L, maxReps = 2)
        val repo = InMemoryRepository(listOf(profile))
        val time = VirtualClockTimeProvider(testScheduler)
        var executions = 0

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    executions++
                    return ExecutionResult.Success("OK")
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        engine.start(profile)
        runCurrent()
        advanceTimeBy(4_000L)
        runCurrent()

        engine.pause()
        assertEquals(AutomationStatus.PAUSED, repo.currentRuntimeState().status)
        assertEquals(6_000L, repo.currentRuntimeState().remainingMillisOnPause)

        // Time passes while paused — must NOT execute
        advanceTimeBy(20_000L)
        runCurrent()
        assertEquals(0, executions)

        engine.resume()
        runCurrent()
        assertEquals(AutomationStatus.RUNNING, repo.currentRuntimeState().status)

        // 5s not enough yet
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(0, executions)

        // Final 1s triggers execution
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, executions)
    }

    @Test
    fun stopCancellation_preventsFutureExecutions() = runTest {
        val profile = testProfile(initialSec = 5L, repeatSec = 5L, maxReps = 5)
        val repo = InMemoryRepository(listOf(profile))
        val time = VirtualClockTimeProvider(testScheduler)
        var executions = 0

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    executions++
                    return ExecutionResult.Success("OK")
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        engine.start(profile)
        runCurrent()
        engine.stop(isEmergency = true)
        assertEquals(AutomationStatus.STOPPED, repo.currentRuntimeState().status)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(0, executions)
    }

    @Test
    fun uncertainInFlightRecovery_haltsWithoutRepeating() = runTest {
        val profile = testProfile(initialSec = 5L, repeatSec = 5L, maxReps = 5)
        val repo = InMemoryRepository(listOf(profile))
        repo.updateRuntimeState {
            it.copy(
                status = AutomationStatus.RUNNING,
                selectedProfileId = profile.id,
                inFlightExecutionId = "crashed-exec"
            )
        }
        val time = VirtualClockTimeProvider(testScheduler)
        var executions = 0

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    executions++
                    return ExecutionResult.Success("Should not run")
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        val decision = engine.recoverAfterProcessOrBoot()
        assertTrue(decision is RecoveryDecision.HaltUncertain)
        assertEquals(AutomationStatus.ERROR, repo.currentRuntimeState().status)

        advanceTimeBy(20_000L)
        runCurrent()
        assertEquals(0, executions)
    }

    @Test
    fun failureExecutionResult_stopsWithoutRepeating() = runTest {
        val profile = testProfile(initialSec = 2L, repeatSec = 2L, maxReps = 5)
        val repo = InMemoryRepository(listOf(profile))
        val time = VirtualClockTimeProvider(testScheduler)
        var executions = 0

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    executions++
                    return ExecutionResult.Failure(
                        outcome = ExecutionOutcome.FIELD_NOT_FOUND,
                        errorMessage = "Input field missing",
                        uncertain = true
                    )
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        engine.start(profile)
        advanceTimeBy(2_000L)
        runCurrent()

        assertEquals(1, executions)
        assertEquals(AutomationStatus.ERROR, repo.currentRuntimeState().status)

        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(1, executions)
    }

    @Test
    fun uncertainSubmission_setsConfirmationPromptAndTracksCounters() = runTest {
        val profile = testProfile(initialSec = 2L, repeatSec = 5L, maxReps = 5)
        val repo = InMemoryRepository(listOf(profile))
        val time = VirtualClockTimeProvider(testScheduler)
        var shouldFailUncertain = true

        val engine = AutomationSchedulerEngine(
            repository = repo,
            executor = object : AutomationExecutor {
                override suspend fun execute(request: ExecutionRequest): ExecutionResult {
                    return if (shouldFailUncertain) {
                        ExecutionResult.Failure(
                            outcome = ExecutionOutcome.UNCERTAIN_SUBMISSION,
                            errorMessage = "Window transitioned before confirmation",
                            uncertain = true,
                            insertionResult = com.macroflow.core.model.InsertionResult.SET_TEXT_VERIFIED,
                            submissionResult = com.macroflow.core.model.SubmissionResult.UNCERTAIN
                        )
                    } else {
                        ExecutionResult.Success(
                            message = "Inserted and submitted",
                            insertionResult = com.macroflow.core.model.InsertionResult.SET_TEXT_VERIFIED,
                            submissionResult = com.macroflow.core.model.SubmissionResult.SEND_BUTTON_ACTIVATED
                        )
                    }
                }
            },
            timeProvider = time,
            scope = backgroundScope
        )

        engine.start(profile)
        advanceTimeBy(2_000L)
        runCurrent()

        val stateAfterFailure = repo.currentRuntimeState()
        assertEquals(AutomationStatus.ERROR, stateAfterFailure.status)
        assertEquals(1, stateAfterFailure.failedExecutionsCount)
        assertEquals(0, stateAfterFailure.successfulExecutionsCount)
        assertTrue(stateAfterFailure.pendingRecoveryConfirmationReason != null)

        // Confirm recovery and allow next scheduled execution to succeed
        shouldFailUncertain = false
        assertTrue(engine.confirmRecoveryAndResume())
        advanceTimeBy(5_000L)
        runCurrent()

        val stateAfterSuccess = repo.currentRuntimeState()
        assertEquals(AutomationStatus.RUNNING, stateAfterSuccess.status)
        assertEquals(1, stateAfterSuccess.successfulExecutionsCount)
        assertEquals(null, stateAfterSuccess.pendingRecoveryConfirmationReason)
    }
}
