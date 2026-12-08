package com.macroflow.app

import com.macroflow.app.ui.automations.ProfileDraft
import com.macroflow.app.ui.automations.ProfileValidationResult
import com.macroflow.app.ui.automations.ProfileValidator
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.SubmissionMethod
import com.macroflow.core.model.TargetApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidatorTest {

    private val chatGpt = TargetApplication(CHATGPT_PACKAGE_NAME, "ChatGPT", true)

    @Test
    fun validDraft_preservesMultilineTextWhitespaceExactly() {
        val rawMultiline = "  Line 1\nLine 2  "
        val draft = ProfileDraft(
            name = "  My Profile  ",
            textToPaste = rawMultiline,
            targetApplication = chatGpt,
            pressEnterAfterPaste = true,
            submissionMethod = SubmissionMethod.SEND_BUTTON_ONLY,
            preserveExistingText = true,
            activateTargetAppBeforeEntry = true
        )
        val result = ProfileValidator.validate(draft, "id-1")
        assertTrue(result is ProfileValidationResult.Valid)
        val profile = (result as ProfileValidationResult.Valid).profile
        assertEquals("My Profile", profile.name)
        assertEquals(rawMultiline, profile.textToPaste)
        assertEquals(SubmissionMethod.SEND_BUTTON_ONLY, profile.behavior.submissionMethod)
    }

    @Test
    fun zeroRepeatWithAutoRepeatEnabled_failsValidation() {
        val draft = ProfileDraft(
            name = "Loop",
            textToPaste = "Continue",
            targetApplication = chatGpt,
            repeatIntervalInput = "0",
            repeatAutomatically = true
        )
        val result = ProfileValidator.validate(draft, "id-2")
        assertTrue(result is ProfileValidationResult.Invalid)
        assertTrue((result as ProfileValidationResult.Invalid).errors.any { it.contains("Repeat interval") })
    }

    @Test
    fun identicalActiveWindowTimes_failsValidation() {
        val draft = ProfileDraft(
            name = "Windowed",
            textToPaste = "Continue",
            targetApplication = chatGpt,
            activeWindowEnabled = true,
            startHourInput = "09",
            startMinuteInput = "00",
            endHourInput = "09",
            endMinuteInput = "00"
        )
        val result = ProfileValidator.validate(draft, "id-3")
        assertTrue(result is ProfileValidationResult.Invalid)
        assertTrue((result as ProfileValidationResult.Invalid).errors.any { it.contains("identical") })
    }
}
