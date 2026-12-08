package com.macroflow.core.accessibility

import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticInputFieldDetectorTest {

    private fun node(
        id: String,
        pkg: String = CHATGPT_PACKAGE_NAME,
        hint: String? = null,
        desc: String? = null,
        buttonLabel: String? = null,
        editable: Boolean = false,
        enabled: Boolean = true,
        visible: Boolean = true,
        clickable: Boolean = false,
        password: Boolean = false,
        top: Int = 1000,
        bottom: Int = 1100
    ) = AccessibleNodeSnapshot(
        nodeId = id,
        packageName = pkg,
        className = if (editable) "android.widget.EditText" else "android.widget.Button",
        hintText = hint,
        contentDescription = desc,
        buttonLabel = buttonLabel,
        isEditable = editable,
        isEnabled = enabled,
        isVisibleToUser = visible,
        isFocusable = true,
        isFocused = false,
        isClickable = clickable,
        isPassword = password,
        boundsTop = top,
        boundsBottom = bottom,
        supportsFocusAction = true,
        supportsAccessibilityFocusAction = true
    )

    @Test
    fun identifyTargetField_ignoresOtherPackagesAndPasswordFields() {
        val result = SemanticInputFieldDetector.identifyTargetField(
            nodes = listOf(
                node("other", pkg = "com.other.app", hint = "Message", editable = true),
                node("pwd", hint = "Password", editable = true, password = true)
            ),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            prioritizeMessageComposer = true
        )
        assertTrue(result is FieldDetectionResult.NoEditableFieldFound)
    }

    @Test
    fun identifyTargetField_rejectsDisabledField() {
        val result = SemanticInputFieldDetector.identifyTargetField(
            nodes = listOf(node("composer", hint = "Message", editable = true, enabled = false)),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            prioritizeMessageComposer = true
        )
        assertTrue(result is FieldDetectionResult.EditableFieldDisabled)
    }

    @Test
    fun identifyTargetField_prioritizesMessageOverSearchForChatGpt() {
        val search = node("search", hint = "Search chats", editable = true, top = 120, bottom = 200)
        val composer = node("composer", hint = "Ask anything", editable = true, top = 1800, bottom = 1920)
        val result = SemanticInputFieldDetector.identifyTargetField(
            nodes = listOf(search, composer),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            prioritizeMessageComposer = true
        )
        assertTrue(result is FieldDetectionResult.Identified)
        assertEquals("composer", (result as FieldDetectionResult.Identified).node.nodeId)
    }

    @Test
    fun identifyTargetField_rejectsAmbiguousEqualFields() {
        val a = node("a", hint = "Type message", editable = true)
        val b = node("b", hint = "Type message", editable = true)
        val result = SemanticInputFieldDetector.identifyTargetField(
            nodes = listOf(a, b),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            prioritizeMessageComposer = true
        )
        assertTrue(result is FieldDetectionResult.AmbiguousFields)
    }

    @Test
    fun identifySendButton_excludesVoiceStopAttachAndMatchesSend() {
        val composer = node("composer", hint = "Message", editable = true, top = 1800, bottom = 1920)
        val voice = node("voice", desc = "Start voice mode", clickable = true, top = 1820, bottom = 1900)
        val attach = node("attach", desc = "Attach file", clickable = true, top = 1820, bottom = 1900)
        val send = node("send", desc = "Send message", clickable = true, top = 1820, bottom = 1900)

        val result = SemanticInputFieldDetector.identifySendButton(
            nodes = listOf(composer, voice, attach, send),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            inputNode = composer
        )
        assertTrue(result is SendButtonDetectionResult.Identified)
        assertEquals("send", (result as SendButtonDetectionResult.Identified).node.nodeId)
    }

    @Test
    fun identifySendButton_detectsDisabledSendButton() {
        val composer = node("composer", hint = "Message", editable = true, top = 1800, bottom = 1920)
        val send = node("send", desc = "Send", clickable = true, enabled = false, top = 1820, bottom = 1900)
        val result = SemanticInputFieldDetector.identifySendButton(
            nodes = listOf(composer, send),
            expectedPackage = CHATGPT_PACKAGE_NAME,
            inputNode = composer
        )
        assertTrue(result is SendButtonDetectionResult.Disabled)
    }
}
