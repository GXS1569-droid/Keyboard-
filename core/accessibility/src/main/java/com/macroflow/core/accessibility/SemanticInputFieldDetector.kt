package com.macroflow.core.accessibility

sealed interface FieldDetectionResult {
    data class Identified(val node: AccessibleNodeSnapshot) : FieldDetectionResult
    data object NoEditableFieldFound : FieldDetectionResult
    data object EditableFieldDisabled : FieldDetectionResult
    data class AmbiguousFields(val candidateCount: Int) : FieldDetectionResult
}

sealed interface SendButtonDetectionResult {
    data class Identified(val node: AccessibleNodeSnapshot) : SendButtonDetectionResult
    data object NotFound : SendButtonDetectionResult
    data object Disabled : SendButtonDetectionResult
    data class Ambiguous(val candidateCount: Int) : SendButtonDetectionResult
}

object SemanticInputFieldDetector {

    private val messageKeywords = listOf(
        "message",
        "ask",
        "prompt",
        "reply",
        "send a message",
        "type a message",
        "write",
        "compose"
    )

    private val chatWordRegex = Regex("\\bchat\\b")

    private val searchKeywords = listOf(
        "search",
        "query",
        "find"
    )

    private val sendPositiveKeywords = listOf(
        "send",
        "submit"
    )

    private val sendNegativeKeywords = listOf(
        "stop",
        "voice",
        "microphone",
        "mic",
        "attach",
        "upload",
        "camera",
        "new chat",
        "cancel",
        "delete"
    )

    fun identifyTargetField(
        nodes: List<AccessibleNodeSnapshot>,
        expectedPackage: String,
        prioritizeMessageComposer: Boolean
    ): FieldDetectionResult {
        val packageEditableNodes = nodes.filter { node ->
            node.packageName == expectedPackage &&
                node.isEditable &&
                node.isVisibleToUser &&
                !node.isPassword
        }

        if (packageEditableNodes.isEmpty()) {
            return FieldDetectionResult.NoEditableFieldFound
        }

        val enabledCandidates = packageEditableNodes.filter { it.isEnabled }
        if (enabledCandidates.isEmpty()) {
            return FieldDetectionResult.EditableFieldDisabled
        }

        if (enabledCandidates.size == 1) {
            return FieldDetectionResult.Identified(enabledCandidates.first())
        }

        val scored = enabledCandidates.map { node ->
            node to scoreInputNode(node, prioritizeMessageComposer)
        }

        val maxScore = scored.maxOf { it.second }
        val topCandidates = scored.filter { it.second == maxScore }.map { it.first }

        if (topCandidates.size > 1 || maxScore <= 0) {
            return FieldDetectionResult.AmbiguousFields(topCandidates.size)
        }

        return FieldDetectionResult.Identified(topCandidates.first())
    }

    fun identifySendButton(
        nodes: List<AccessibleNodeSnapshot>,
        expectedPackage: String,
        inputNode: AccessibleNodeSnapshot
    ): SendButtonDetectionResult {
        val semanticMatches = nodes.filter { node ->
            if (node.packageName != expectedPackage || !node.isVisibleToUser || node.isEditable) {
                return@filter false
            }
            if (!node.isClickable) return@filter false

            val label = buildString {
                node.contentDescription?.let { append(it.lowercase()).append(' ') }
                node.buttonLabel?.let { append(it.lowercase()).append(' ') }
                node.hintText?.let { append(it.lowercase()).append(' ') }
            }.trim()

            if (label.isEmpty()) return@filter false
            val matchesSend = sendPositiveKeywords.any { label.contains(it) }
            val matchesNegative = sendNegativeKeywords.any { label.contains(it) }
            val nearComposer = node.boundsTop >= (inputNode.boundsTop - 160)
            matchesSend && !matchesNegative && nearComposer
        }

        if (semanticMatches.isEmpty()) {
            return SendButtonDetectionResult.NotFound
        }

        val enabledMatches = semanticMatches.filter { it.isEnabled }
        if (enabledMatches.isEmpty()) {
            return SendButtonDetectionResult.Disabled
        }

        if (enabledMatches.size > 1) {
            val exactSend = enabledMatches.filter { node ->
                val desc = (node.contentDescription ?: node.buttonLabel ?: "").trim().lowercase()
                desc == "send" || desc == "send message" || desc == "send prompt"
            }
            return if (exactSend.size == 1) {
                SendButtonDetectionResult.Identified(exactSend.first())
            } else {
                SendButtonDetectionResult.Ambiguous(enabledMatches.size)
            }
        }

        return SendButtonDetectionResult.Identified(enabledMatches.first())
    }

    private fun scoreInputNode(
        node: AccessibleNodeSnapshot,
        prioritizeMessageComposer: Boolean
    ): Int {
        var score = 0
        val semanticText = buildString {
            node.hintText?.let { append(it.lowercase()).append(' ') }
            node.contentDescription?.let { append(it.lowercase()).append(' ') }
        }

        val hasSearchCue = searchKeywords.any { semanticText.contains(it) }
        val hasMessageCue = !hasSearchCue &&
            (messageKeywords.any { semanticText.contains(it) } || chatWordRegex.containsMatchIn(semanticText))

        if (prioritizeMessageComposer) {
            if (hasMessageCue) score += 20
            if (hasSearchCue) score += 4
        } else {
            if (hasMessageCue) score += 14
            if (hasSearchCue) score += 12
        }

        if (node.className?.contains("EditText", ignoreCase = true) == true) {
            score += 4
        }

        if (node.isFocused) {
            score += 3
        }

        if (prioritizeMessageComposer && hasMessageCue && node.boundsBottom > 0) {
            score += 2
        }

        return score
    }
}
