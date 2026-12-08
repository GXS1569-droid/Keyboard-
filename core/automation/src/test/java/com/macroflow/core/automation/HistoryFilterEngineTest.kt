package com.macroflow.core.automation

import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.HistoryFilterCategory
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterEngineTest {

    private val entries = listOf(
        AutomationExecution(
            id = "exec-success-1",
            timestampEpochMs = 1_700_000_000_000L,
            scheduledTimestampEpochMs = 1_699_999_999_500L,
            durationMs = 420L,
            profileId = "p1",
            profileName = "ChatGPT Continue Loop",
            targetPackageName = CHATGPT_PACKAGE_NAME,
            targetAppName = "ChatGPT",
            outcome = ExecutionOutcome.SUCCESS,
            message = "Inserted and submitted",
            insertionResult = InsertionResult.SET_TEXT_VERIFIED,
            submissionResult = SubmissionResult.SEND_BUTTON_ACTIVATED
        ),
        AutomationExecution(
            id = "exec-fail-2",
            timestampEpochMs = 1_700_000_100_000L,
            profileId = "p2",
            profileName = "Notes Summary",
            targetPackageName = "com.example.notes",
            targetAppName = "Notes",
            outcome = ExecutionOutcome.FIELD_NOT_FOUND,
            message = "No editable input found",
            failureReason = "Input field not visible"
        ),
        AutomationExecution(
            id = "exec-uncertain-3",
            timestampEpochMs = 1_700_000_200_000L,
            profileId = "p1",
            profileName = "ChatGPT Continue Loop",
            targetPackageName = CHATGPT_PACKAGE_NAME,
            targetAppName = "ChatGPT",
            outcome = ExecutionOutcome.UNCERTAIN_SUBMISSION,
            message = "Window changed after click",
            insertionResult = InsertionResult.SET_TEXT_VERIFIED,
            submissionResult = SubmissionResult.UNCERTAIN,
            failureReason = "Uncertain submission"
        ),
        AutomationExecution(
            id = "exec-cancel-4",
            timestampEpochMs = 1_700_000_300_000L,
            profileId = "p1",
            profileName = "ChatGPT Continue Loop",
            targetPackageName = CHATGPT_PACKAGE_NAME,
            targetAppName = "ChatGPT",
            outcome = ExecutionOutcome.STOPPED_BY_USER,
            message = "Automation stopped by user"
        )
    )

    @Test
    fun filterByCategory_returnsMatchingEntries() {
        assertEquals(4, HistoryFilterEngine.filter(entries, HistoryFilterQuery(HistoryFilterCategory.ALL)).size)
        assertEquals(listOf("exec-success-1"), HistoryFilterEngine.filter(entries, HistoryFilterQuery(HistoryFilterCategory.SUCCESSFUL)).map { it.id })
        assertEquals(listOf("exec-fail-2"), HistoryFilterEngine.filter(entries, HistoryFilterQuery(HistoryFilterCategory.FAILED)).map { it.id })
        assertEquals(listOf("exec-uncertain-3"), HistoryFilterEngine.filter(entries, HistoryFilterQuery(HistoryFilterCategory.UNCERTAIN)).map { it.id })
        assertEquals(listOf("exec-cancel-4"), HistoryFilterEngine.filter(entries, HistoryFilterQuery(HistoryFilterCategory.CANCELLED)).map { it.id })
    }

    @Test
    fun filterBySearchProfileAndTarget_narrowsResults() {
        val byProfile = HistoryFilterEngine.filter(entries, HistoryFilterQuery(profileId = "p2"))
        assertEquals(listOf("exec-fail-2"), byProfile.map { it.id })

        val byTarget = HistoryFilterEngine.filter(entries, HistoryFilterQuery(targetPackage = CHATGPT_PACKAGE_NAME))
        assertEquals(3, byTarget.size)

        val bySearch = HistoryFilterEngine.filter(entries, HistoryFilterQuery(searchText = "uncertain-3"))
        assertEquals(listOf("exec-uncertain-3"), bySearch.map { it.id })
    }

    @Test
    fun exportCsvAndText_containDiagnosticsWithoutConversationData() {
        val csv = HistoryLogExporter.toCsv(entries)
        assertTrue(csv.contains("execution_id,scheduled_time,actual_time,duration_ms"))
        assertTrue(csv.contains("exec-success-1"))
        assertTrue(csv.contains("SET_TEXT_VERIFIED"))
        assertFalse(csv.contains("private_conversation"))

        val txt = HistoryLogExporter.toPlainText(entries)
        assertTrue(txt.contains("Privacy Note: Logs exclude private conversation content."))
        assertTrue(txt.contains("exec-uncertain-3"))
    }

    @Test
    fun recoveryAdviceMapper_providesActionableHintsForAllErrorModes() {
        listOf(
            ExecutionOutcome.TARGET_UNAVAILABLE,
            ExecutionOutcome.PERMISSION_MISSING,
            ExecutionOutcome.FIELD_NOT_FOUND,
            ExecutionOutcome.INSERTION_FAILED,
            ExecutionOutcome.SUBMISSION_FAILED,
            ExecutionOutcome.UNCERTAIN_SUBMISSION,
            ExecutionOutcome.UNCERTAIN_INTERRUPTED
        ).forEach { outcome ->
            assertNotNull("Expected recovery hint for $outcome", RecoveryAdviceMapper.adviceFor(outcome))
        }
    }
}
