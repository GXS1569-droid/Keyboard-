package com.macroflow.core.automation

import com.macroflow.core.model.ActiveTimeWindow
import com.macroflow.core.model.AutomationBehavior
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.IntervalUnit
import com.macroflow.core.model.RuntimeAutomationState
import com.macroflow.core.model.TargetApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ScheduleCalculatorTest {

    private fun sampleProfile(
        initialDelay: Long = 30L,
        initialUnit: IntervalUnit = IntervalUnit.MINUTES,
        repeatInterval: Long = 10L,
        repeatUnit: IntervalUnit = IntervalUnit.MINUTES,
        maxRepetitions: Int? = 5,
        pauseBetweenSeconds: Int = 0,
        repeatAutomatically: Boolean = true,
        isEnabled: Boolean = true,
        window: ActiveTimeWindow = ActiveTimeWindow()
    ) = AutomationProfile(
        id = "p1",
        name = "Test Profile",
        textToPaste = "Continue",
        targetApplication = TargetApplication(CHATGPT_PACKAGE_NAME, "ChatGPT", true),
        schedule = AutomationSchedule(
            initialDelayAmount = initialDelay,
            initialDelayUnit = initialUnit,
            repeatIntervalAmount = repeatInterval,
            repeatIntervalUnit = repeatUnit,
            maxRepetitions = maxRepetitions,
            activeWindow = window
        ),
        autoSubmit = true,
        isEnabled = isEnabled,
        behavior = AutomationBehavior(
            repeatAutomatically = repeatAutomatically,
            pauseBetweenExecutionsSeconds = pauseBetweenSeconds
        )
    )

    @Test
    fun initialDelayCalculation_supportsSecondsMinutesHours() {
        assertEquals(15_000L, ScheduleCalculator.computeInitialDelayMs(sampleProfile(15L, IntervalUnit.SECONDS)))
        assertEquals(1_800_000L, ScheduleCalculator.computeInitialDelayMs(sampleProfile(30L, IntervalUnit.MINUTES)))
        assertEquals(7_200_000L, ScheduleCalculator.computeInitialDelayMs(sampleProfile(2L, IntervalUnit.HOURS)))
    }

    @Test
    fun repeatIntervalCalculation_includesPauseBetweenExecutions() {
        val profile = sampleProfile(
            repeatInterval = 2L,
            repeatUnit = IntervalUnit.MINUTES,
            pauseBetweenSeconds = 15
        )
        assertEquals(135_000L, ScheduleCalculator.computeRepeatDelayMs(profile))
    }

    @Test
    fun invalidSchedules_areRejected() {
        assertTrue(ScheduleCalculator.validateSchedule(sampleProfile(initialDelay = -1L)) is ScheduleValidation.Invalid)
        assertTrue(ScheduleCalculator.validateSchedule(sampleProfile(repeatInterval = 0L, repeatAutomatically = true)) is ScheduleValidation.Invalid)
        assertTrue(ScheduleCalculator.validateSchedule(sampleProfile(maxRepetitions = 0)) is ScheduleValidation.Invalid)
        assertTrue(ScheduleCalculator.validateSchedule(sampleProfile(isEnabled = false)) is ScheduleValidation.Invalid)
        assertTrue(
            ScheduleCalculator.validateSchedule(
                sampleProfile(window = ActiveTimeWindow(enabled = true, startHour = 9, startMinute = 0, endHour = 9, endMinute = 0))
            ) is ScheduleValidation.Invalid
        )
    }

    @Test
    fun evaluateRecovery_haltsUncertainInFlightExecution() {
        val state = RuntimeAutomationState(
            status = AutomationStatus.RUNNING,
            selectedProfileId = "p1",
            inFlightExecutionId = "exec-123"
        )
        val decision = ScheduleCalculator.evaluateRecovery(
            state = state,
            profile = sampleProfile(),
            nowEpochMs = 1_000_000L,
            nowElapsedMs = 5_000L,
            currentBootCount = 2
        )
        assertTrue(decision is RecoveryDecision.HaltUncertain)
    }

    @Test
    fun evaluateRecovery_usesMonotonicTimeWithinSameBootAndWallClockAfterReboot() {
        val state = RuntimeAutomationState(
            status = AutomationStatus.RUNNING,
            selectedProfileId = "p1",
            nextExecutionEpochMs = 200_000L,
            nextExecutionElapsedMs = 80_000L,
            bootCountSnapshot = 3
        )
        val sameBootDecision = ScheduleCalculator.evaluateRecovery(
            state = state,
            profile = sampleProfile(),
            nowEpochMs = 150_000L,
            nowElapsedMs = 50_000L,
            currentBootCount = 3
        ) as RecoveryDecision.ResumeRunning
        assertEquals(80_000L, sameBootDecision.nextExecutionElapsedMs)
        assertEquals(false, sameBootDecision.missedWhileOffline)

        val rebootedDecision = ScheduleCalculator.evaluateRecovery(
            state = state,
            profile = sampleProfile(),
            nowEpochMs = 150_000L,
            nowElapsedMs = 2_000L,
            currentBootCount = 4
        ) as RecoveryDecision.ResumeRunning
        // Wall clock remaining = 200_000 - 150_000 = 50_000ms -> elapsed target = 2_000 + 50_000 = 52_000
        assertEquals(52_000L, rebootedDecision.nextExecutionElapsedMs)
        assertEquals(false, rebootedDecision.missedWhileOffline)
    }

    @Test
    fun activeWindow_shiftsOutsideTimestampToWindowStart() {
        val tz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 7, 7, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val shifted = ScheduleCalculator.adjustForActiveWindow(
            candidateEpochMs = cal.timeInMillis,
            window = ActiveTimeWindow(enabled = true, startHour = 9, startMinute = 0, endHour = 17, endMinute = 0),
            timeZone = tz
        )
        val shiftedCal = Calendar.getInstance(tz).apply { timeInMillis = shifted }
        assertEquals(9, shiftedCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, shiftedCal.get(Calendar.MINUTE))
    }
}
