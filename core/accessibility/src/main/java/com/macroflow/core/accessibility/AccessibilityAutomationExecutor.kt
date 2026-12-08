package com.macroflow.core.accessibility

import com.macroflow.core.automation.AutomationExecutor
import com.macroflow.core.automation.ExecutionRequest
import com.macroflow.core.automation.ExecutionResult
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionMethod
import com.macroflow.core.model.SubmissionResult
import kotlinx.coroutines.delay
import java.util.Collections

/**
 * Stage 4 & 5 AutomationExecutor:
 * 1. Guards against duplicate execution IDs.
 * 2. Verifies AccessibilityService connection and target app installation.
 * 3. Brings target app to foreground when configured, or verifies it is already active.
 * 4. Inspects accessible UI nodes strictly within the expected target package.
 * 5. Identifies and focuses the semantic input field without screen-coordinate taps.
 * 6. Inserts configured text via ACTION_SET_TEXT (or clipboard fallback) and verifies it.
 * 7. Submits via configured SubmissionMethod (Send button / Enter key / Paste only).
 * 8. Protects against mid-execution cancellation and uncertain submission states.
 */
class AccessibilityAutomationExecutor(
    private val accessibilityAccessor: AccessibilityNodeAccessor,
    private val isTargetInstalled: (String) -> Boolean,
    private val isExecutionCancelled: () -> Boolean = { false },
    private val foregroundWaitTimeoutMs: Long = 2_400L,
    private val foregroundPollStepMs: Long = 300L
) : AutomationExecutor {

    private val processedExecutionIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    override suspend fun execute(request: ExecutionRequest): ExecutionResult {
        if (!processedExecutionIds.add(request.executionId)) {
            return ExecutionResult.Cancelled(
                reason = "Duplicate execution request blocked for executionId=${request.executionId}."
            )
        }

        if (isExecutionCancelled()) {
            return ExecutionResult.Cancelled("Execution aborted before start because schedule was stopped or paused.")
        }

        val profile = request.profile
        val target = profile.targetApplication

        if (!accessibilityAccessor.isServiceConnected()) {
            return ExecutionResult.Failure(
                outcome = ExecutionOutcome.PERMISSION_MISSING,
                errorMessage = "Accessibility permission is disabled or was revoked. Enable MacroFlow in Android Accessibility Settings.",
                uncertain = false,
                failureReason = "AccessibilityService not connected"
            )
        }

        if (!isTargetInstalled(target.packageName)) {
            return ExecutionResult.Failure(
                outcome = ExecutionOutcome.TARGET_UNAVAILABLE,
                errorMessage = "Target app ${target.displayName} (${target.packageName}) is not installed.",
                uncertain = false,
                failureReason = "Target app package missing"
            )
        }

        var activePackage = accessibilityAccessor.currentForegroundPackage()
        if (activePackage != target.packageName && profile.behavior.activateTargetAppBeforeEntry) {
            val launched = accessibilityAccessor.launchTargetApplication(target.packageName)
            if (launched) {
                var waited = 0L
                while (waited < foregroundWaitTimeoutMs) {
                    if (isExecutionCancelled()) {
                        return ExecutionResult.Cancelled("Execution cancelled while waiting for ${target.displayName} to open.")
                    }
                    activePackage = accessibilityAccessor.currentForegroundPackage()
                    if (activePackage == target.packageName) break
                    if (foregroundPollStepMs > 0L) {
                        delay(foregroundPollStepMs)
                        waited += foregroundPollStepMs
                    } else {
                        break
                    }
                }
                activePackage = accessibilityAccessor.currentForegroundPackage()
            }
        }

        if (activePackage != target.packageName) {
            val activeLabel = activePackage ?: "unknown/none"
            return ExecutionResult.Failure(
                outcome = ExecutionOutcome.TARGET_UNAVAILABLE,
                errorMessage = "Target app ${target.displayName} is not in the foreground (active app: $activeLabel). Stopped safely without interacting.",
                uncertain = false,
                failureReason = "Target app not foreground ($activeLabel)"
            )
        }

        if (isExecutionCancelled()) {
            return ExecutionResult.Cancelled("Execution cancelled before inspecting input fields.")
        }

        val nodes = accessibilityAccessor.inspectActiveWindowNodes(target.packageName)
        val detection = SemanticInputFieldDetector.identifyTargetField(
            nodes = nodes,
            expectedPackage = target.packageName,
            prioritizeMessageComposer = target.isChatGptDefault
        )

        val targetNode = when (detection) {
            is FieldDetectionResult.Identified -> detection.node
            FieldDetectionResult.NoEditableFieldFound -> {
                return ExecutionResult.Failure(
                    outcome = ExecutionOutcome.FIELD_NOT_FOUND,
                    errorMessage = "No visible editable input field was found in ${target.displayName}.",
                    uncertain = false,
                    failureReason = "No editable input field"
                )
            }
            FieldDetectionResult.EditableFieldDisabled -> {
                return ExecutionResult.Failure(
                    outcome = ExecutionOutcome.FIELD_NOT_FOUND,
                    errorMessage = "Editable input field in ${target.displayName} is currently disabled.",
                    uncertain = false,
                    failureReason = "Input field disabled"
                )
            }
            is FieldDetectionResult.AmbiguousFields -> {
                return ExecutionResult.Failure(
                    outcome = ExecutionOutcome.FIELD_NOT_FOUND,
                    errorMessage = "Detected ${detection.candidateCount} ambiguous editable fields in ${target.displayName}; stopped safely.",
                    uncertain = false,
                    failureReason = "Ambiguous input fields (${detection.candidateCount})"
                )
            }
        }

        when (val focusResult = accessibilityAccessor.focusNode(target.packageName, targetNode.nodeId)) {
            FocusAttemptResult.Focused -> Unit
            is FocusAttemptResult.Failed -> {
                return ExecutionResult.Failure(
                    outcome = ExecutionOutcome.FIELD_NOT_FOUND,
                    errorMessage = focusResult.reason,
                    uncertain = false,
                    failureReason = focusResult.reason
                )
            }
        }

        if (isExecutionCancelled()) {
            return ExecutionResult.Cancelled("Execution cancelled after focusing field, before text insertion.")
        }

        val insertionResult = if (profile.behavior.pasteAutomatically) {
            when (
                val insertAttempt = accessibilityAccessor.insertText(
                    expectedPackage = target.packageName,
                    nodeId = targetNode.nodeId,
                    text = profile.textToPaste,
                    preserveExistingText = profile.behavior.preserveExistingText
                )
            ) {
                is TextInsertionAttemptResult.Inserted -> insertAttempt.method
                is TextInsertionAttemptResult.Failed -> {
                    return ExecutionResult.Failure(
                        outcome = ExecutionOutcome.INSERTION_FAILED,
                        errorMessage = insertAttempt.reason,
                        uncertain = false,
                        insertionResult = InsertionResult.FAILED,
                        submissionResult = SubmissionResult.NOT_REQUESTED,
                        failureReason = insertAttempt.reason
                    )
                }
            }
        } else {
            InsertionResult.NOT_REQUESTED
        }

        val effectiveSubmissionMethod = resolveSubmissionMethod(profile)
        if (effectiveSubmissionMethod == SubmissionMethod.PASTE_ONLY) {
            return ExecutionResult.Success(
                message = "Inserted text into ${target.displayName} (submission disabled).",
                insertionResult = insertionResult,
                submissionResult = SubmissionResult.NOT_REQUESTED
            )
        }

        if (isExecutionCancelled()) {
            return ExecutionResult.Cancelled(
                reason = "Execution cancelled after text insertion, before submission.",
                insertionResult = insertionResult,
                submissionResult = SubmissionResult.NOT_REQUESTED
            )
        }

        // Refresh window nodes after text insertion because Send button often transitions from disabled/mic to enabled Send
        val postInsertNodes = accessibilityAccessor.inspectActiveWindowNodes(target.packageName)
        val submitAttempt = performSubmission(
            method = effectiveSubmissionMethod,
            expectedPackage = target.packageName,
            inputNode = targetNode,
            latestNodes = postInsertNodes
        )

        return when (submitAttempt) {
            is SubmissionAttemptResult.Submitted -> {
                ExecutionResult.Success(
                    message = "Inserted and submitted in ${target.displayName} (${submitAttempt.method.label}).",
                    insertionResult = insertionResult,
                    submissionResult = submitAttempt.method
                )
            }
            is SubmissionAttemptResult.Uncertain -> {
                ExecutionResult.Failure(
                    outcome = ExecutionOutcome.UNCERTAIN_SUBMISSION,
                    errorMessage = submitAttempt.reason,
                    uncertain = true,
                    insertionResult = insertionResult,
                    submissionResult = SubmissionResult.UNCERTAIN,
                    failureReason = submitAttempt.reason
                )
            }
            is SubmissionAttemptResult.Failed -> {
                ExecutionResult.Failure(
                    outcome = ExecutionOutcome.SUBMISSION_FAILED,
                    errorMessage = submitAttempt.reason,
                    uncertain = false,
                    insertionResult = insertionResult,
                    submissionResult = SubmissionResult.FAILED,
                    failureReason = submitAttempt.reason
                )
            }
        }
    }

    private fun resolveSubmissionMethod(profile: com.macroflow.core.model.AutomationProfile): SubmissionMethod {
        if (!profile.behavior.pressEnterAfterPaste) return SubmissionMethod.PASTE_ONLY
        return profile.behavior.submissionMethod
    }

    private fun performSubmission(
        method: SubmissionMethod,
        expectedPackage: String,
        inputNode: AccessibleNodeSnapshot,
        latestNodes: List<AccessibleNodeSnapshot>
    ): SubmissionAttemptResult {
        val activeNodes = latestNodes.ifEmpty { listOf(inputNode) }
        val activeInput = activeNodes.firstOrNull { it.nodeId == inputNode.nodeId }
            ?: when (
                val redetect = SemanticInputFieldDetector.identifyTargetField(
                    nodes = activeNodes,
                    expectedPackage = expectedPackage,
                    prioritizeMessageComposer = true
                )
            ) {
                is FieldDetectionResult.Identified -> redetect.node
                else -> inputNode
            }

        return when (method) {
            SubmissionMethod.PASTE_ONLY -> SubmissionAttemptResult.Submitted(SubmissionResult.NOT_REQUESTED)
            SubmissionMethod.SEND_BUTTON_ONLY -> trySendButton(expectedPackage, activeInput, activeNodes)
            SubmissionMethod.ENTER_KEY_ONLY -> accessibilityAccessor.submitWithEnter(expectedPackage, activeInput.nodeId)
            SubmissionMethod.SEND_BUTTON_OR_ENTER -> {
                val sendAttempt = trySendButton(expectedPackage, activeInput, activeNodes)
                when (sendAttempt) {
                    is SubmissionAttemptResult.Submitted,
                    is SubmissionAttemptResult.Uncertain -> sendAttempt
                    is SubmissionAttemptResult.Failed -> {
                        // Fall back to Enter only when Send button did not dispatch (never after Uncertain)
                        val enterAttempt = accessibilityAccessor.submitWithEnter(expectedPackage, activeInput.nodeId)
                        when (enterAttempt) {
                            is SubmissionAttemptResult.Submitted,
                            is SubmissionAttemptResult.Uncertain -> enterAttempt
                            is SubmissionAttemptResult.Failed -> SubmissionAttemptResult.Failed(
                                "Send button (${sendAttempt.reason}) and Enter fallback (${enterAttempt.reason}) both failed."
                            )
                        }
                    }
                }
            }
        }
    }

    private fun trySendButton(
        expectedPackage: String,
        inputNode: AccessibleNodeSnapshot,
        nodes: List<AccessibleNodeSnapshot>
    ): SubmissionAttemptResult {
        return when (val sendDetection = SemanticInputFieldDetector.identifySendButton(nodes, expectedPackage, inputNode)) {
            is SendButtonDetectionResult.Identified -> {
                accessibilityAccessor.clickSendButton(expectedPackage, sendDetection.node.nodeId)
            }
            SendButtonDetectionResult.NotFound -> {
                SubmissionAttemptResult.Failed("No semantic Send or Submit button found near the composer.")
            }
            SendButtonDetectionResult.Disabled -> {
                SubmissionAttemptResult.Failed("Send button is currently disabled and cannot be activated.")
            }
            is SendButtonDetectionResult.Ambiguous -> {
                SubmissionAttemptResult.Failed(
                    "Multiple ambiguous Send buttons (${sendDetection.candidateCount}) matched; stopped safely."
                )
            }
        }
    }
}
