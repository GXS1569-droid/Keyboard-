package com.macroflow.core.automation

import com.macroflow.core.model.ActiveTimeWindow
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.RuntimeAutomationState
import java.util.Calendar
import java.util.TimeZone

sealed interface ScheduleValidation {
    data object Valid : ScheduleValidation
    data class Invalid(val reason: String) : ScheduleValidation
}

sealed interface RecoveryDecision {
    data object NoOp : RecoveryDecision
    data class HaltUncertain(val reason: String) : RecoveryDecision
    data class ResumeRunning(
        val nextExecutionEpochMs: Long,
        val nextExecutionElapsedMs: Long,
        val missedWhileOffline: Boolean
    ) : RecoveryDecision
}

object ScheduleCalculator {

    fun validateSchedule(profile: AutomationProfile): ScheduleValidation {
        if (!profile.isEnabled) {
            return ScheduleValidation.Invalid("Profile \"${profile.name}\" is disabled.")
        }
        val schedule = profile.schedule
        if (schedule.initialDelayAmount < 0L) {
            return ScheduleValidation.Invalid("Initial delay cannot be negative.")
        }
        if (schedule.repeatIntervalAmount < 0L) {
            return ScheduleValidation.Invalid("Repeat interval cannot be negative.")
        }
        if (profile.behavior.repeatAutomatically && schedule.repeatIntervalMillis() <= 0L) {
            return ScheduleValidation.Invalid("Repeat interval must be greater than 0 when automatic repeat is enabled.")
        }
        val maxReps = schedule.maxRepetitions
        if (maxReps != null && maxReps <= 0) {
            return ScheduleValidation.Invalid("Maximum repetitions must be at least 1 or unlimited.")
        }
        if (profile.behavior.pauseBetweenExecutionsSeconds < 0) {
            return ScheduleValidation.Invalid("Pause between executions cannot be negative.")
        }
        val w = schedule.activeWindow
        if (w.enabled) {
            val validBounds = w.startHour in 0..23 &&
                w.startMinute in 0..59 &&
                w.endHour in 0..23 &&
                w.endMinute in 0..59
            if (!validBounds) {
                return ScheduleValidation.Invalid("Active time window contains out-of-range hours or minutes.")
            }
            if (w.startHour == w.endHour && w.startMinute == w.endMinute) {
                return ScheduleValidation.Invalid("Active time window start and end times cannot be identical.")
            }
        }
        return ScheduleValidation.Valid
    }

    fun computeInitialDelayMs(profile: AutomationProfile): Long =
        profile.schedule.initialDelayMillis().coerceAtLeast(0L)

    fun computeRepeatDelayMs(profile: AutomationProfile): Long {
        val base = profile.schedule.repeatIntervalMillis()
        val pause = profile.behavior.pauseBetweenExecutionsSeconds.coerceAtLeast(0) * 1000L
        return base + pause
    }

    fun computeRemainingRepetitions(maxRepetitions: Int?, completedRepetitions: Int): Int? {
        return maxRepetitions?.let { (it - completedRepetitions).coerceAtLeast(0) }
    }

    fun adjustForActiveWindow(
        candidateEpochMs: Long,
        window: ActiveTimeWindow,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (!window.enabled) return candidateEpochMs

        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = candidateEpochMs }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMinuteOfDay = window.startHour * 60 + window.startMinute
        val endMinuteOfDay = window.endHour * 60 + window.endMinute

        val insideWindow = if (startMinuteOfDay < endMinuteOfDay) {
            minuteOfDay in startMinuteOfDay until endMinuteOfDay
        } else {
            // Overnight window e.g. 22:00 - 06:00
            minuteOfDay >= startMinuteOfDay || minuteOfDay < endMinuteOfDay
        }

        if (insideWindow) return candidateEpochMs

        val target = Calendar.getInstance(timeZone).apply {
            timeInMillis = candidateEpochMs
            set(Calendar.HOUR_OF_DAY, window.startHour)
            set(Calendar.MINUTE, window.startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= candidateEpochMs) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    fun evaluateRecovery(
        state: RuntimeAutomationState,
        profile: AutomationProfile?,
        nowEpochMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int?
    ): RecoveryDecision {
        if (state.inFlightExecutionId != null) {
            return RecoveryDecision.HaltUncertain(
                "Process terminated while execution ${state.inFlightExecutionId} was in flight. Auto-repeat halted to prevent duplicate submission."
            )
        }

        if (state.status != AutomationStatus.RUNNING || profile == null) {
            return RecoveryDecision.NoOp
        }

        val sameBoot = currentBootCount != null &&
            state.bootCountSnapshot != null &&
            currentBootCount == state.bootCountSnapshot

        val nextElapsed = state.nextExecutionElapsedMs
        val nextEpoch = state.nextExecutionEpochMs
        val remainingMs = if (sameBoot && nextElapsed != null) {
            nextElapsed - nowElapsedMs
        } else if (nextEpoch != null) {
            nextEpoch - nowEpochMs
        } else {
            return RecoveryDecision.HaltUncertain("Missing execution deadline after process recovery.")
        }

        return if (remainingMs > 0L) {
            RecoveryDecision.ResumeRunning(
                nextExecutionEpochMs = nowEpochMs + remainingMs,
                nextExecutionElapsedMs = nowElapsedMs + remainingMs,
                missedWhileOffline = false
            )
        } else {
            // Missed deadline while process was dead / device was off: do not burst-replay stale executions.
            // Schedule cleanly from now using repeat interval (or initial delay if initial run never occurred).
            val nextDelay = if (state.isInitialExecutionPending) {
                computeInitialDelayMs(profile).coerceAtLeast(5_000L)
            } else {
                computeRepeatDelayMs(profile).coerceAtLeast(5_000L)
            }
            val nextEpoch = adjustForActiveWindow(nowEpochMs + nextDelay, profile.schedule.activeWindow)
            val delta = (nextEpoch - nowEpochMs).coerceAtLeast(0L)
            RecoveryDecision.ResumeRunning(
                nextExecutionEpochMs = nextEpoch,
                nextExecutionElapsedMs = nowElapsedMs + delta,
                missedWhileOffline = true
            )
        }
    }
}
