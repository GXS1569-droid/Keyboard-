package com.macroflow.core.accessibility

import com.macroflow.core.automation.ExecutionRequest
import com.macroflow.core.automation.ExecutionResult
import com.macroflow.core.model.AutomationBehavior
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionMethod
import com.macroflow.core.model.SubmissionResult
import com.macroflow.core.model.TargetApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityAutomationExecutorTest {

    private class FakeAccessibilityAccessor(
        var connected: Boolean = true,
        var foregroundPackage: String? = CHATGPT_PACKAGE_NAME,
        var launchSucceeds: Boolean = true,
        var launchTargetPackageOnLaunch: Boolean = true,
        var nodes: List<AccessibleNodeSnapshot> = defaultNodes(),
        var focusResult: FocusAttemptResult = FocusAttemptResult.Focused,
        var insertionResult: TextInsertionAttemptResult = TextInsertionAttemptResult.Inserted(InsertionResult.SET_TEXT_VERIFIED),
        var enterResult: SubmissionAttemptResult = SubmissionAttemptResult.Submitted(SubmissionResult.ENTER_KEY_SUBMITTED),
        var sendClickResult: SubmissionAttemptResult = SubmissionAttemptResult.Submitted(SubmissionResult.SEND_BUTTON_ACTIVATED)
    ) : AccessibilityNodeAccessor {
        var launchCalled = 0
        var insertCalled = 0
        var sendClicked = 0
        var enterSubmitted = 0
        var lastPreserveExisting: Boolean? = null

        override fun isServiceConnected(): Boolean = connected
        override fun currentForegroundPackage(): String? = foregroundPackage
        override fun launchTargetApplication(packageName: String): Boolean {
            launchCalled++
            if (launchSucceeds && launchTargetPackageOnLaunch) {
                foregroundPackage = packageName
            }
            return launchSucceeds
        }

        override fun inspectActiveWindowNodes(expectedPackage: String): List<AccessibleNodeSnapshot> = nodes
        override fun focusNode(expectedPackage: String, nodeId: String): FocusAttemptResult = focusResult
        override fun insertText(
            expectedPackage: String,
            nodeId: String,
            text: String,
            preserveExistingText: Boolean
        ): TextInsertionAttemptResult {
            insertCalled++
            lastPreserveExisting = preserveExistingText
            return insertionResult
        }

        override fun submitWithEnter(expectedPackage: String, nodeId: String): SubmissionAttemptResult {
            enterSubmitted++
            return enterResult
        }

        override fun clickSendButton(expectedPackage: String, buttonNodeId: String): SubmissionAttemptResult {
            sendClicked++
            return sendClickResult
        }

        companion object {
            fun defaultNodes(sendEnabled: Boolean = true): List<AccessibleNodeSnapshot> = listOf(
                AccessibleNodeSnapshot(
                    nodeId = "composer-1",
                    packageName = CHATGPT_PACKAGE_NAME,
                    className = "android.widget.EditText",
                    hintText = "Message",
                    contentDescription = "Message input",
                    isEditable = true,
                    isEnabled = true,
                    isVisibleToUser = true,
                    isFocusable = true,
                    isFocused = true,
                    isPassword = false,
                    boundsTop = 1800,
                    boundsBottom = 1920,
                    supportsFocusAction = true,
                    supportsAccessibilityFocusAction = true
                ),
                AccessibleNodeSnapshot(
                    nodeId = "send-1",
                    packageName = CHATGPT_PACKAGE_NAME,
                    className = "android.widget.ImageButton",
                    hintText = null,
                    contentDescription = "Send",
                    buttonLabel = "Send",
                    isEditable = false,
                    isEnabled = sendEnabled,
                    isVisibleToUser = true,
                    isFocusable = true,
                    isFocused = false,
                    isClickable = true,
                    isPassword = false,
                    boundsTop = 1820,
                    boundsBottom = 1900,
                    supportsFocusAction = true,
                    supportsAccessibilityFocusAction = true
                )
            )
        }
    }

    private fun testProfile(
        submissionMethod: SubmissionMethod = SubmissionMethod.SEND_BUTTON_OR_ENTER,
        pressEnterAfterPaste: Boolean = true,
        activateTargetApp: Boolean = false,
        preserveExistingText: Boolean = true
    ) = AutomationProfile(
        id = "p1",
        name = "ChatGPT Continue",
        textToPaste = "Continue",
        targetApplication = TargetApplication(CHATGPT_PACKAGE_NAME, "ChatGPT", true),
        schedule = AutomationSchedule(),
        autoSubmit = pressEnterAfterPaste,
        isEnabled = true,
        behavior = AutomationBehavior(
            pasteAutomatically = true,
            pressEnterAfterPaste = pressEnterAfterPaste,
            submissionMethod = submissionMethod,
            preserveExistingText = preserveExistingText,
            activateTargetAppBeforeEntry = activateTargetApp
        )
    )

    private fun request(
        execId: String = "exec-1",
        profile: AutomationProfile = testProfile()
    ) = ExecutionRequest(
        executionId = execId,
        profile = profile,
        repetitionNumber = 1,
        requestedAtEpochMs = 1_000L
    )

    @Test
    fun missingAccessibilityPermission_failsSafely() = runTest {
        val accessor = FakeAccessibilityAccessor(connected = false)
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(request())
        assertTrue(result is ExecutionResult.Failure)
        assertEquals(ExecutionOutcome.PERMISSION_MISSING, (result as ExecutionResult.Failure).outcome)
        assertEquals(0, accessor.insertCalled)
    }

    @Test
    fun wrongForegroundApp_withoutAutoActivate_failsSafely() = runTest {
        val accessor = FakeAccessibilityAccessor(foregroundPackage = "com.android.launcher")
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(request(profile = testProfile(activateTargetApp = false)))
        assertTrue(result is ExecutionResult.Failure)
        assertEquals(ExecutionOutcome.TARGET_UNAVAILABLE, (result as ExecutionResult.Failure).outcome)
        assertEquals(0, accessor.insertCalled)
    }

    @Test
    fun autoActivateTargetApp_launchesAndCompletesInsertionAndSend() = runTest {
        val accessor = FakeAccessibilityAccessor(foregroundPackage = "com.android.launcher")
        val executor = AccessibilityAutomationExecutor(
            accessor,
            isTargetInstalled = { true },
            foregroundWaitTimeoutMs = 300L,
            foregroundPollStepMs = 0L
        )
        val result = executor.execute(request(profile = testProfile(activateTargetApp = true)))
        assertTrue(result is ExecutionResult.Success)
        val success = result as ExecutionResult.Success
        assertEquals(1, accessor.launchCalled)
        assertEquals(InsertionResult.SET_TEXT_VERIFIED, success.insertionResult)
        assertEquals(SubmissionResult.SEND_BUTTON_ACTIVATED, success.submissionResult)
    }

    @Test
    fun clipboardFallback_succeedsAndRecordsInsertionMethod() = runTest {
        val accessor = FakeAccessibilityAccessor(
            insertionResult = TextInsertionAttemptResult.Inserted(InsertionResult.CLIPBOARD_PASTE_VERIFIED)
        )
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(request())
        assertTrue(result is ExecutionResult.Success)
        assertEquals(InsertionResult.CLIPBOARD_PASTE_VERIFIED, (result as ExecutionResult.Success).insertionResult)
    }

    @Test
    fun insertionFailure_stopsBeforeSubmission() = runTest {
        val accessor = FakeAccessibilityAccessor(
            insertionResult = TextInsertionAttemptResult.Failed("Field rejected ACTION_SET_TEXT")
        )
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(request())
        assertTrue(result is ExecutionResult.Failure)
        val failure = result as ExecutionResult.Failure
        assertEquals(ExecutionOutcome.INSERTION_FAILED, failure.outcome)
        assertEquals(InsertionResult.FAILED, failure.insertionResult)
        assertEquals(0, accessor.sendClicked)
        assertEquals(0, accessor.enterSubmitted)
    }

    @Test
    fun disabledSendButton_withSendOnly_failsSafely_withFallback_usesEnter() = runTest {
        val accessor = FakeAccessibilityAccessor(
            nodes = FakeAccessibilityAccessor.defaultNodes(sendEnabled = false)
        )
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })

        val sendOnly = executor.execute(
            request(execId = "e1", profile = testProfile(submissionMethod = SubmissionMethod.SEND_BUTTON_ONLY))
        )
        assertTrue(sendOnly is ExecutionResult.Failure)
        assertEquals(ExecutionOutcome.SUBMISSION_FAILED, (sendOnly as ExecutionResult.Failure).outcome)

        val fallback = executor.execute(
            request(execId = "e2", profile = testProfile(submissionMethod = SubmissionMethod.SEND_BUTTON_OR_ENTER))
        )
        assertTrue(fallback is ExecutionResult.Success)
        assertEquals(SubmissionResult.ENTER_KEY_SUBMITTED, (fallback as ExecutionResult.Success).submissionResult)
        assertEquals(1, accessor.enterSubmitted)
    }

    @Test
    fun pasteOnly_insertsWithoutSubmitting() = runTest {
        val accessor = FakeAccessibilityAccessor()
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(
            request(profile = testProfile(pressEnterAfterPaste = false))
        )
        assertTrue(result is ExecutionResult.Success)
        val success = result as ExecutionResult.Success
        assertEquals(InsertionResult.SET_TEXT_VERIFIED, success.insertionResult)
        assertEquals(SubmissionResult.NOT_REQUESTED, success.submissionResult)
        assertEquals(0, accessor.sendClicked)
        assertEquals(0, accessor.enterSubmitted)
    }

    @Test
    fun duplicateExecutionId_isBlocked() = runTest {
        val accessor = FakeAccessibilityAccessor()
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val first = executor.execute(request(execId = "dup-1"))
        val second = executor.execute(request(execId = "dup-1"))
        assertTrue(first is ExecutionResult.Success)
        assertTrue(second is ExecutionResult.Cancelled)
        assertEquals(1, accessor.insertCalled)
    }

    @Test
    fun midExecutionCancellation_abortsWithoutSubmission() = runTest {
        var cancelled = false
        val accessor = FakeAccessibilityAccessor()
        val executor = AccessibilityAutomationExecutor(
            accessibilityAccessor = accessor,
            isTargetInstalled = { true },
            isExecutionCancelled = { cancelled }
        )
        cancelled = true
        val result = executor.execute(request(execId = "cancel-1"))
        assertTrue(result is ExecutionResult.Cancelled)
        assertEquals(0, accessor.insertCalled)
        assertEquals(0, accessor.sendClicked)
    }

    @Test
    fun uncertainSubmission_returnsUncertainFailureFlag() = runTest {
        val accessor = FakeAccessibilityAccessor(
            sendClickResult = SubmissionAttemptResult.Uncertain("Window transitioned before confirmation")
        )
        val executor = AccessibilityAutomationExecutor(accessor, isTargetInstalled = { true })
        val result = executor.execute(request(execId = "uncertain-1"))
        assertTrue(result is ExecutionResult.Failure)
        val failure = result as ExecutionResult.Failure
        assertEquals(ExecutionOutcome.UNCERTAIN_SUBMISSION, failure.outcome)
        assertTrue(failure.uncertain)
        assertEquals(SubmissionResult.UNCERTAIN, failure.submissionResult)
    }
}
