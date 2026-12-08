package com.macroflow.core.keyboard

import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.KeyboardMacroButton

data class EditorConnectionDescriptor(
    val isConnected: Boolean,
    val inputType: Int,
    val imeOptions: Int,
    val packageName: String? = null
) {
    val isEditable: Boolean
        get() = isConnected && inputType != InputType.TYPE_NULL

    val isPasswordField: Boolean
        get() = KeyboardPrivacyGuard.isPasswordInputType(inputType)

    val isMultiline: Boolean
        get() = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
}

object KeyboardPrivacyGuard {
    fun isPasswordInputType(inputType: Int): Boolean {
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (klass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}

sealed interface MacroDispatchResult {
    data object Inserted : MacroDispatchResult
    data object NoValidInputConnection : MacroDispatchResult
    data object UnsupportedEditorAction : MacroDispatchResult
}

interface ImeInputTarget {
    fun descriptor(): EditorConnectionDescriptor
    fun commitText(text: CharSequence, newCursorPosition: Int): Boolean
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean
    fun sendKeyCode(keyCode: Int, metaState: Int): Boolean
    fun performEditorAction(actionCode: Int): Boolean
}

class AndroidImeInputTarget(
    private val inputConnectionProvider: () -> InputConnection?,
    private val editorInfoProvider: () -> EditorInfo?
) : ImeInputTarget {

    override fun descriptor(): EditorConnectionDescriptor {
        val ic = inputConnectionProvider()
        val info = editorInfoProvider()
        return EditorConnectionDescriptor(
            isConnected = ic != null && info != null,
            inputType = info?.inputType ?: InputType.TYPE_NULL,
            imeOptions = info?.imeOptions ?: 0,
            packageName = info?.packageName
        )
    }

    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
        val ic = inputConnectionProvider() ?: return false
        return runCatching { ic.commitText(text, newCursorPosition) }.getOrDefault(false)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val ic = inputConnectionProvider() ?: return false
        return runCatching { ic.deleteSurroundingText(beforeLength, afterLength) }.getOrDefault(false)
    }

    override fun sendKeyCode(keyCode: Int, metaState: Int): Boolean {
        val ic = inputConnectionProvider() ?: return false
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState)
        return runCatching {
            ic.sendKeyEvent(down) && ic.sendKeyEvent(up)
        }.getOrDefault(false)
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        val ic = inputConnectionProvider() ?: return false
        return runCatching { ic.performEditorAction(actionCode) }.getOrDefault(false)
    }
}

/**
 * Pure-logic controller handling standard typing, special keys, modifiers, macro insertion,
 * manual profile text insertion, and strict password/connection safety checks.
 * Never logs or persists user keystrokes.
 */
class InputConnectionController(
    private val target: ImeInputTarget
) {
    var layer: KeyboardLayer = KeyboardLayer.ALPHA
        private set
    var shiftState: ShiftState = ShiftState.OFF
        private set
    var ctrlActive: Boolean = false
        private set
    var altActive: Boolean = false
        private set

    fun currentDescriptor(): EditorConnectionDescriptor = target.descriptor()

    fun resetTransientModifiers() {
        ctrlActive = false
        altActive = false
        if (shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
        }
    }

    fun handleKeyAction(action: KeyAction): MacroDispatchResult {
        return when (action) {
            is KeyAction.SwitchLayer -> {
                layer = action.layer
                MacroDispatchResult.Inserted
            }
            KeyAction.Shift -> {
                shiftState = when (shiftState) {
                    ShiftState.OFF -> ShiftState.SINGLE
                    ShiftState.SINGLE -> ShiftState.CAPS_LOCK
                    ShiftState.CAPS_LOCK -> ShiftState.OFF
                }
                MacroDispatchResult.Inserted
            }
            KeyAction.ToggleCtrl -> {
                ctrlActive = !ctrlActive
                MacroDispatchResult.Inserted
            }
            KeyAction.ToggleAlt -> {
                altActive = !altActive
                MacroDispatchResult.Inserted
            }
            KeyAction.SwitchIme -> MacroDispatchResult.Inserted
            is KeyAction.Character -> commitCharacter(action.char)
            KeyAction.Space -> commitCharacter(" ")
            KeyAction.Backspace -> sendBackspace()
            KeyAction.Enter -> sendEnter()
            KeyAction.Tab -> dispatchKeyCode(KeyEvent.KEYCODE_TAB)
            KeyAction.Escape -> dispatchKeyCode(KeyEvent.KEYCODE_ESCAPE)
            is KeyAction.Arrow -> {
                val keyCode = when (action.direction) {
                    ArrowDirection.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                    ArrowDirection.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                    ArrowDirection.UP -> KeyEvent.KEYCODE_DPAD_UP
                    ArrowDirection.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                }
                dispatchKeyCode(keyCode)
            }
        }
    }

    fun insertMacro(macro: KeyboardMacroButton): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) {
            return MacroDispatchResult.NoValidInputConnection
        }
        val textOk = if (macro.textToInsert.isNotEmpty()) {
            target.commitText(macro.textToInsert, 1)
        } else {
            true
        }
        if (!textOk) return MacroDispatchResult.UnsupportedEditorAction

        return if (macro.pressEnterAfterInsert) {
            sendEnter()
        } else {
            MacroDispatchResult.Inserted
        }
    }

    fun insertAutomationProfileText(profile: AutomationProfile): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) {
            return MacroDispatchResult.NoValidInputConnection
        }
        if (profile.textToPaste.isEmpty()) {
            return MacroDispatchResult.UnsupportedEditorAction
        }
        val ok = target.commitText(profile.textToPaste, 1)
        return if (ok) MacroDispatchResult.Inserted else MacroDispatchResult.UnsupportedEditorAction
    }

    private fun commitCharacter(charStr: String): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) {
            return MacroDispatchResult.NoValidInputConnection
        }

        if ((ctrlActive || altActive) && charStr.length == 1) {
            val keyCode = keyCodeForAscii(charStr[0])
            if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                val result = dispatchKeyCode(keyCode)
                resetTransientModifiers()
                return result
            }
        }

        val committed = target.commitText(charStr, 1)
        if (shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
        }
        ctrlActive = false
        altActive = false
        return if (committed) MacroDispatchResult.Inserted else MacroDispatchResult.UnsupportedEditorAction
    }

    private fun sendBackspace(): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) return MacroDispatchResult.NoValidInputConnection
        val deleted = target.deleteSurroundingText(1, 0)
        if (!deleted) {
            return dispatchKeyCode(KeyEvent.KEYCODE_DEL)
        }
        return MacroDispatchResult.Inserted
    }

    fun sendEnter(): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) return MacroDispatchResult.NoValidInputConnection

        val noEnterAction = (desc.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val actionId = desc.imeOptions and EditorInfo.IME_MASK_ACTION

        if (!noEnterAction && !desc.isMultiline &&
            actionId != EditorInfo.IME_ACTION_NONE &&
            actionId != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            if (target.performEditorAction(actionId)) {
                return MacroDispatchResult.Inserted
            }
        }

        return dispatchKeyCode(KeyEvent.KEYCODE_ENTER)
    }

    private fun dispatchKeyCode(keyCode: Int): MacroDispatchResult {
        val desc = target.descriptor()
        if (!desc.isEditable) return MacroDispatchResult.NoValidInputConnection

        var metaState = 0
        if (ctrlActive) metaState = metaState or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (altActive) metaState = metaState or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        if (shiftState != ShiftState.OFF) metaState = metaState or KeyEvent.META_SHIFT_ON

        return if (target.sendKeyCode(keyCode, metaState)) {
            MacroDispatchResult.Inserted
        } else {
            MacroDispatchResult.UnsupportedEditorAction
        }
    }

    private fun keyCodeForAscii(ch: Char): Int {
        val upper = ch.uppercaseChar()
        return when (upper) {
            in 'A'..'Z' -> KeyEvent.KEYCODE_A + (upper - 'A')
            in '0'..'9' -> KeyEvent.KEYCODE_0 + (upper - '0')
            ' ' -> KeyEvent.KEYCODE_SPACE
            else -> KeyEvent.KEYCODE_UNKNOWN
        }
    }
}
