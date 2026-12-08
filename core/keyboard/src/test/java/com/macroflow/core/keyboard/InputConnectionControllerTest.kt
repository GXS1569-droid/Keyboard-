package com.macroflow.core.keyboard

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationSchedule
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.KeyboardMacroButton
import com.macroflow.core.model.TargetApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputConnectionControllerTest {

    private class FakeImeInputTarget(
        var connected: Boolean = true,
        var inputType: Int = InputType.TYPE_CLASS_TEXT,
        var imeOptions: Int = EditorInfo.IME_ACTION_SEND,
        var editorActionResult: Boolean = true
    ) : ImeInputTarget {
        val committedTexts = mutableListOf<String>()
        val deletedCounts = mutableListOf<Pair<Int, Int>>()
        val sentKeyCodes = mutableListOf<Pair<Int, Int>>()
        val performedEditorActions = mutableListOf<Int>()

        override fun descriptor(): EditorConnectionDescriptor = EditorConnectionDescriptor(
            isConnected = connected,
            inputType = inputType,
            imeOptions = imeOptions,
            packageName = CHATGPT_PACKAGE_NAME
        )

        override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
            committedTexts.add(text.toString())
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            deletedCounts.add(beforeLength to afterLength)
            return true
        }

        override fun sendKeyCode(keyCode: Int, metaState: Int): Boolean {
            sentKeyCodes.add(keyCode to metaState)
            return true
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            performedEditorActions.add(actionCode)
            return editorActionResult
        }
    }

    @Test
    fun noValidInputConnection_blocksTextAndMacroInsertion() {
        val target = FakeImeInputTarget(connected = false)
        val controller = InputConnectionController(target)

        val charRes = controller.handleKeyAction(KeyAction.Character("a"))
        val macroRes = controller.insertMacro(
            KeyboardMacroButton("m1", "Continue", "Continue", pressEnterAfterInsert = true)
        )

        assertEquals(MacroDispatchResult.NoValidInputConnection, charRes)
        assertEquals(MacroDispatchResult.NoValidInputConnection, macroRes)
        assertTrue(target.committedTexts.isEmpty())
    }

    @Test
    fun typeNullInputType_isRejectedAsNonEditable() {
        val target = FakeImeInputTarget(connected = true, inputType = InputType.TYPE_NULL)
        val controller = InputConnectionController(target)

        val res = controller.insertMacro(KeyboardMacroButton("m1", "Git Status", "git status"))
        assertEquals(MacroDispatchResult.NoValidInputConnection, res)
        assertTrue(target.committedTexts.isEmpty())
    }

    @Test
    fun macroInsertion_commitsExactTextAndOptionalEnterAction() {
        val target = FakeImeInputTarget(
            connected = true,
            inputType = InputType.TYPE_CLASS_TEXT,
            imeOptions = EditorInfo.IME_ACTION_SEND
        )
        val controller = InputConnectionController(target)

        val res = controller.insertMacro(
            KeyboardMacroButton(
                id = "m1",
                label = "Continue",
                textToInsert = "Continue",
                pressEnterAfterInsert = true
            )
        )

        assertEquals(MacroDispatchResult.Inserted, res)
        assertEquals(listOf("Continue"), target.committedTexts)
        assertEquals(listOf(EditorInfo.IME_ACTION_SEND), target.performedEditorActions)
    }

    @Test
    fun automationProfileInsertion_commitsConfiguredProfileTextWithoutAutoStart() {
        val target = FakeImeInputTarget(connected = true)
        val controller = InputConnectionController(target)
        val profile = AutomationProfile(
            id = "p1",
            name = "Summary",
            textToPaste = "Summarize progress so far",
            targetApplication = TargetApplication(CHATGPT_PACKAGE_NAME, "ChatGPT", true),
            schedule = AutomationSchedule()
        )

        val res = controller.insertAutomationProfileText(profile)
        assertEquals(MacroDispatchResult.Inserted, res)
        assertEquals(listOf("Summarize progress so far"), target.committedTexts)
    }

    @Test
    fun passwordFieldFlags_areAccuratelyDetected() {
        assertTrue(KeyboardPrivacyGuard.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(KeyboardPrivacyGuard.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(KeyboardPrivacyGuard.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(KeyboardPrivacyGuard.isPasswordInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(KeyboardPrivacyGuard.isPasswordInputType(InputType.TYPE_CLASS_TEXT))
    }

    @Test
    fun shiftAndModifiers_resetAfterSingleCharacterAndSendKeyCodes() {
        val target = FakeImeInputTarget(connected = true)
        val controller = InputConnectionController(target)

        controller.handleKeyAction(KeyAction.Shift)
        assertEquals(ShiftState.SINGLE, controller.shiftState)
        controller.handleKeyAction(KeyAction.Character("A"))
        assertEquals(ShiftState.OFF, controller.shiftState)
        assertEquals(listOf("A"), target.committedTexts)

        controller.handleKeyAction(KeyAction.ToggleCtrl)
        assertTrue(controller.ctrlActive)
        controller.handleKeyAction(KeyAction.Character("c"))
        assertFalse(controller.ctrlActive)
        assertEquals(1, target.sentKeyCodes.size)
        assertEquals(KeyEvent.KEYCODE_C, target.sentKeyCodes[0].first)
        assertTrue((target.sentKeyCodes[0].second and KeyEvent.META_CTRL_ON) != 0)
    }
}
