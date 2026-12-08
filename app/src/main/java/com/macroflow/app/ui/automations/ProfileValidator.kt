package com.macroflow.app.ui.automations

import com.macroflow.core.model.ActiveTimeWindow
import com.macroflow.core.model.AutomationBehavior
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.IntervalUnit
import com.macroflow.core.model.SubmissionMethod
import com.macroflow.core.model.TargetApplication

data class ProfileDraft(
    val existingId: String? = null,
    val name: String = "",
    val textToPaste: String = "Continue",
    val targetApplication: TargetApplication,
    val initialDelayInput: String = "30",
    val initialDelayUnit: IntervalUnit = IntervalUnit.MINUTES,
    val repeatIntervalInput: String = "30",
    val repeatIntervalUnit: IntervalUnit = IntervalUnit.MINUTES,
    val unlimitedRepetitions: Boolean = false,
    val maxRepetitionsInput: String = "6",
    val activeWindowEnabled: Boolean = false,
    val startHourInput: String = "09",
    val startMinuteInput: String = "00",
    val endHourInput: String = "18",
    val endMinuteInput: String = "00",
    val isEnabled: Boolean = true,
    val pasteAutomatically: Boolean = true,
    val pressEnterAfterPaste: Boolean = true,
    val submissionMethod: SubmissionMethod = SubmissionMethod.SEND_BUTTON_OR_ENTER,
    val preserveExistingText: Boolean = true,
    val activateTargetAppBeforeEntry: Boolean = true,
    val repeatAutomatically: Boolean = true,
    val pauseBetweenInput: String = "0",
    val stopWhenTargetUnreachable: Boolean = true
) {
    companion object {
        fun fromProfile(profile: AutomationProfile): ProfileDraft = ProfileDraft(
            existingId = profile.id,
            name = profile.name,
            textToPaste = profile.textToPaste,
            targetApplication = profile.targetApplication,
            initialDelayInput = profile.schedule.initialDelayAmount.toString(),
            initialDelayUnit = profile.schedule.initialDelayUnit,
            repeatIntervalInput = profile.schedule.repeatIntervalAmount.toString(),
            repeatIntervalUnit = profile.schedule.repeatIntervalUnit,
            unlimitedRepetitions = profile.schedule.maxRepetitions == null,
            maxRepetitionsInput = (profile.schedule.maxRepetitions ?: 6).toString(),
            activeWindowEnabled = profile.schedule.activeWindow.enabled,
            startHourInput = profile.schedule.activeWindow.startHour.toString().padStart(2, '0'),
            startMinuteInput = profile.schedule.activeWindow.startMinute.toString().padStart(2, '0'),
            endHourInput = profile.schedule.activeWindow.endHour.toString().padStart(2, '0'),
            endMinuteInput = profile.schedule.activeWindow.endMinute.toString().padStart(2, '0'),
            isEnabled = profile.isEnabled,
            pasteAutomatically = profile.behavior.pasteAutomatically,
            pressEnterAfterPaste = profile.behavior.pressEnterAfterPaste,
            submissionMethod = profile.behavior.submissionMethod,
            preserveExistingText = profile.behavior.preserveExistingText,
            activateTargetAppBeforeEntry = profile.behavior.activateTargetAppBeforeEntry,
            repeatAutomatically = profile.behavior.repeatAutomatically,
            pauseBetweenInput = profile.behavior.pauseBetweenExecutionsSeconds.toString(),
            stopWhenTargetUnreachable = profile.behavior.stopWhenTargetUnreachable
        )
    }
}

sealed interface ProfileValidationResult {
    data class Valid(val profile: AutomationProfile) : ProfileValidationResult
    data class Invalid(val errors: List<String>) : ProfileValidationResult
}

object ProfileValidator {

    fun validate(draft: ProfileDraft, generatedId: String): ProfileValidationResult {
        val errors = mutableListOf<String>()

        if (draft.name.isBlank()) {
            errors.add("Profile name cannot be empty.")
        }

        if (draft.pasteAutomatically && draft.textToPaste.isEmpty()) {
            errors.add("Text to paste cannot be empty when automatic pasting is enabled.")
        }

        if (draft.targetApplication.packageName.isBlank()) {
            errors.add("A target application must be selected.")
        }

        val initialDelay = draft.initialDelayInput.trim().toLongOrNull()
        if (initialDelay == null || initialDelay < 0L) {
            errors.add("Initial delay must be zero or a positive whole number.")
        }

        val repeatInterval = draft.repeatIntervalInput.trim().toLongOrNull()
        if (repeatInterval == null || repeatInterval < 0L) {
            errors.add("Repeat interval must be a positive whole number.")
        } else if (draft.repeatAutomatically && repeatInterval == 0L) {
            errors.add("Repeat interval cannot be 0 when automatic repeat is enabled (prevents infinite loops).")
        }

        val maxReps: Int? = if (draft.unlimitedRepetitions) {
            null
        } else {
            val parsed = draft.maxRepetitionsInput.trim().toIntOrNull()
            if (parsed == null || parsed <= 0) {
                errors.add("Maximum repetition count must be at least 1, or enable Unlimited.")
                null
            } else {
                parsed
            }
        }

        val pauseBetween = draft.pauseBetweenInput.trim().toIntOrNull()
        if (pauseBetween == null || pauseBetween < 0) {
            errors.add("Pause between executions must be zero or a positive number of seconds.")
        }

        val startHour = draft.startHourInput.trim().toIntOrNull()
        val startMin = draft.startMinuteInput.trim().toIntOrNull()
        val endHour = draft.endHourInput.trim().toIntOrNull()
        val endMin = draft.endMinuteInput.trim().toIntOrNull()

        if (draft.activeWindowEnabled) {
            val validTimes = startHour != null && startHour in 0..23 &&
                startMin != null && startMin in 0..59 &&
                endHour != null && endHour in 0..23 &&
                endMin != null && endMin in 0..59
            if (!validTimes) {
                errors.add("Active window start and end times must use valid 24-hour values (00:00–23:59).")
            } else if (startHour == endHour && startMin == endMin) {
                errors.add("Active window start time and end time cannot be identical.")
            }
        }

        if (errors.isNotEmpty()) {
            return ProfileValidationResult.Invalid(errors)
        }

        val safeRepeat = (repeatInterval ?: 1L).coerceAtLeast(1L)
        val effectiveSubmissionMethod = if (!draft.pressEnterAfterPaste) {
            SubmissionMethod.PASTE_ONLY
        } else if (draft.submissionMethod == SubmissionMethod.PASTE_ONLY) {
            SubmissionMethod.SEND_BUTTON_OR_ENTER
        } else {
            draft.submissionMethod
        }

        val profile = AutomationProfile(
            id = draft.existingId ?: generatedId,
            name = draft.name.trim(),
            // Preserve exact configured text without trimming user whitespace/newlines
            textToPaste = draft.textToPaste,
            targetApplication = draft.targetApplication,
            schedule = AutomationSchedule(
                initialDelayAmount = initialDelay ?: 0L,
                initialDelayUnit = draft.initialDelayUnit,
                repeatIntervalAmount = safeRepeat,
                repeatIntervalUnit = draft.repeatIntervalUnit,
                maxRepetitions = maxReps,
                activeWindow = ActiveTimeWindow(
                    enabled = draft.activeWindowEnabled,
                    startHour = (startHour ?: 9).coerceIn(0, 23),
                    startMinute = (startMin ?: 0).coerceIn(0, 59),
                    endHour = (endHour ?: 18).coerceIn(0, 23),
                    endMinute = (endMin ?: 0).coerceIn(0, 59)
                )
            ),
            autoSubmit = draft.pressEnterAfterPaste && effectiveSubmissionMethod != SubmissionMethod.PASTE_ONLY,
            isEnabled = draft.isEnabled,
            behavior = AutomationBehavior(
                pasteAutomatically = draft.pasteAutomatically,
                pressEnterAfterPaste = draft.pressEnterAfterPaste,
                submissionMethod = effectiveSubmissionMethod,
                preserveExistingText = draft.preserveExistingText,
                activateTargetAppBeforeEntry = draft.activateTargetAppBeforeEntry,
                repeatAutomatically = draft.repeatAutomatically,
                pauseBetweenExecutionsSeconds = pauseBetween ?: 0,
                stopWhenTargetUnreachable = draft.stopWhenTargetUnreachable
            )
        )
        return ProfileValidationResult.Valid(profile)
    }
}
