package com.macroflow.core.automation

import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.model.HistoryFilterCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryFilterQuery(
    val category: HistoryFilterCategory = HistoryFilterCategory.ALL,
    val searchText: String = "",
    val profileId: String? = null,
    val targetPackage: String? = null
)

object HistoryFilterEngine {

    fun categoryFor(outcome: ExecutionOutcome): HistoryFilterCategory {
        return when (outcome) {
            ExecutionOutcome.SUCCESS,
            ExecutionOutcome.COMPLETED -> HistoryFilterCategory.SUCCESSFUL
            ExecutionOutcome.UNCERTAIN_SUBMISSION,
            ExecutionOutcome.UNCERTAIN_INTERRUPTED -> HistoryFilterCategory.UNCERTAIN
            ExecutionOutcome.CANCELLED,
            ExecutionOutcome.PAUSED_BY_USER,
            ExecutionOutcome.STOPPED_BY_USER,
            ExecutionOutcome.EMERGENCY_STOPPED -> HistoryFilterCategory.CANCELLED
            ExecutionOutcome.PERMISSION_MISSING,
            ExecutionOutcome.TARGET_UNAVAILABLE,
            ExecutionOutcome.FIELD_NOT_FOUND,
            ExecutionOutcome.INSERTION_FAILED,
            ExecutionOutcome.SUBMISSION_FAILED,
            ExecutionOutcome.STAGE_PENDING,
            ExecutionOutcome.FAILED -> HistoryFilterCategory.FAILED
        }
    }

    fun filter(
        entries: List<AutomationExecution>,
        query: HistoryFilterQuery
    ): List<AutomationExecution> {
        val search = query.searchText.trim().lowercase()
        return entries.filter { entry ->
            val categoryMatch = query.category == HistoryFilterCategory.ALL ||
                categoryFor(entry.outcome) == query.category
            val profileMatch = query.profileId.isNullOrBlank() || entry.profileId == query.profileId
            val targetMatch = query.targetPackage.isNullOrBlank() || entry.targetPackageName == query.targetPackage
            val searchMatch = if (search.isEmpty()) {
                true
            } else {
                entry.id.lowercase().contains(search) ||
                    entry.profileName.lowercase().contains(search) ||
                    entry.targetPackageName.lowercase().contains(search) ||
                    entry.targetAppName.lowercase().contains(search) ||
                    entry.outcome.name.lowercase().contains(search) ||
                    entry.message.lowercase().contains(search) ||
                    (entry.failureReason?.lowercase()?.contains(search) == true)
            }
            categoryMatch && profileMatch && targetMatch && searchMatch
        }
    }
}

object HistoryLogExporter {

    fun toCsv(entries: List<AutomationExecution>): String {
        val df = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("execution_id,scheduled_time,actual_time,duration_ms,profile_name,target_app,target_package,outcome,insertion_result,submission_result,failure_reason,message")
        entries.forEach { entry ->
            val scheduled = entry.scheduledTimestampEpochMs?.let { df.format(Date(it)) } ?: ""
            val actual = df.format(Date(entry.timestampEpochMs))
            val appName = entry.targetAppName.ifBlank { entry.targetPackageName }
            sb.appendLine(
                listOf(
                    entry.id,
                    scheduled,
                    actual,
                    entry.durationMs.toString(),
                    entry.profileName,
                    appName,
                    entry.targetPackageName,
                    entry.outcome.name,
                    entry.insertionResult.name,
                    entry.submissionResult.name,
                    entry.failureReason.orEmpty(),
                    entry.message
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun toPlainText(entries: List<AutomationExecution>): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        if (entries.isEmpty()) return "MacroFlow Execution History (0 entries)\n"
        return buildString {
            appendLine("MacroFlow Execution History (${entries.size} entries)")
            appendLine("Privacy Note: Logs exclude private conversation content.")
            appendLine("=".repeat(60))
            entries.forEach { entry ->
                appendLine("Execution ID : ${entry.id}")
                appendLine("Profile      : ${entry.profileName}")
                appendLine("Target App   : ${entry.targetAppName.ifBlank { entry.targetPackageName }} (${entry.targetPackageName})")
                entry.scheduledTimestampEpochMs?.let {
                    appendLine("Scheduled    : ${df.format(Date(it))}")
                }
                appendLine("Executed     : ${df.format(Date(entry.timestampEpochMs))} (${entry.durationMs} ms)")
                appendLine("Outcome      : ${entry.outcome.name}")
                appendLine("Insertion    : ${entry.insertionResult.label}")
                appendLine("Submission   : ${entry.submissionResult.label}")
                entry.failureReason?.let { appendLine("Failure      : $it") }
                entry.recoveryHint?.let { appendLine("Recovery     : $it") }
                appendLine("Summary      : ${entry.message}")
                appendLine("-".repeat(60))
            }
        }
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return "\"${clean.replace("\"", "\"\"")}\""
    }
}
