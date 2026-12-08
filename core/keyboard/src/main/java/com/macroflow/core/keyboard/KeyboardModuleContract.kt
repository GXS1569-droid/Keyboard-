package com.macroflow.core.keyboard

/**
 * Module boundary and layout engine for MacroFlow's native InputMethodService keyboard.
 */
data class KeyboardMacroSlot(
    val id: String,
    val label: String,
    val insertText: String
)

interface KeyboardModuleContract {
    fun supportedSpecialKeys(): List<String>
}

enum class KeyboardLayer {
    ALPHA,
    NUMBERS,
    SYMBOLS
}

enum class ShiftState {
    OFF,
    SINGLE,
    CAPS_LOCK
}

enum class ArrowDirection {
    LEFT,
    DOWN,
    UP,
    RIGHT
}

sealed interface KeyAction {
    data class Character(val char: String) : KeyAction
    data object Shift : KeyAction
    data object Backspace : KeyAction
    data object Space : KeyAction
    data object Enter : KeyAction
    data object Tab : KeyAction
    data object Escape : KeyAction
    data object ToggleCtrl : KeyAction
    data object ToggleAlt : KeyAction
    data class Arrow(val direction: ArrowDirection) : KeyAction
    data class SwitchLayer(val layer: KeyboardLayer) : KeyAction
    data object SwitchIme : KeyAction
}

data class KeySpec(
    val label: String,
    val accessibilityLabel: String,
    val action: KeyAction,
    val weight: Float = 1.0f,
    val isModifierOrFunction: Boolean = false
)

object KeyboardLayoutEngine : KeyboardModuleContract {

    override fun supportedSpecialKeys(): List<String> = listOf(
        "ESC", "TAB", "CTRL", "ALT", "LEFT", "DOWN", "UP", "RIGHT", "SHIFT", "BACKSPACE", "SPACE", "ENTER"
    )

    fun buildRows(
        layer: KeyboardLayer,
        shiftState: ShiftState,
        ctrlActive: Boolean,
        altActive: Boolean,
        compactScreen: Boolean = false
    ): List<List<KeySpec>> {
        val utilityRow = buildUtilityRow(ctrlActive, altActive, compactScreen)
        val mainRows = when (layer) {
            KeyboardLayer.ALPHA -> buildAlphaRows(shiftState, compactScreen)
            KeyboardLayer.NUMBERS -> buildNumberRows(compactScreen)
            KeyboardLayer.SYMBOLS -> buildSymbolRows(compactScreen)
        }
        return listOf(utilityRow) + mainRows
    }

    private fun buildUtilityRow(
        ctrlActive: Boolean,
        altActive: Boolean,
        compactScreen: Boolean
    ): List<KeySpec> = listOf(
        KeySpec("Esc", "Escape key", KeyAction.Escape, weight = 1.05f, isModifierOrFunction = true),
        KeySpec("Tab", "Tab key", KeyAction.Tab, weight = 1.05f, isModifierOrFunction = true),
        KeySpec(
            label = if (ctrlActive) "CTRL*" else "Ctrl",
            accessibilityLabel = if (ctrlActive) "Control modifier active" else "Control modifier",
            action = KeyAction.ToggleCtrl,
            weight = 1.05f,
            isModifierOrFunction = true
        ),
        KeySpec(
            label = if (altActive) "ALT*" else "Alt",
            accessibilityLabel = if (altActive) "Alt modifier active" else "Alt modifier",
            action = KeyAction.ToggleAlt,
            weight = 1.0f,
            isModifierOrFunction = true
        ),
        KeySpec("◀", "Left arrow", KeyAction.Arrow(ArrowDirection.LEFT), weight = 0.9f, isModifierOrFunction = true),
        KeySpec("▼", "Down arrow", KeyAction.Arrow(ArrowDirection.DOWN), weight = 0.9f, isModifierOrFunction = true),
        KeySpec("▲", "Up arrow", KeyAction.Arrow(ArrowDirection.UP), weight = 0.9f, isModifierOrFunction = true),
        KeySpec("▶", "Right arrow", KeyAction.Arrow(ArrowDirection.RIGHT), weight = 0.9f, isModifierOrFunction = true),
        KeySpec(
            label = if (compactScreen) "🌐" else "IME",
            accessibilityLabel = "Switch system keyboard",
            action = KeyAction.SwitchIme,
            weight = 0.95f,
            isModifierOrFunction = true
        )
    )

    private fun buildAlphaRows(shiftState: ShiftState, compactScreen: Boolean): List<List<KeySpec>> {
        val uppercase = shiftState != ShiftState.OFF
        fun key(c: String): KeySpec {
            val out = if (uppercase) c.uppercase() else c.lowercase()
            return KeySpec(out, out, KeyAction.Character(out), weight = 1.0f)
        }

        val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map(::key)
        val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map(::key)
        val shiftLabel = when (shiftState) {
            ShiftState.OFF -> "⇧"
            ShiftState.SINGLE -> "⬆"
            ShiftState.CAPS_LOCK -> "⇪"
        }
        val shiftDesc = when (shiftState) {
            ShiftState.OFF -> "Shift off"
            ShiftState.SINGLE -> "Shift active"
            ShiftState.CAPS_LOCK -> "Caps lock active"
        }
        val row3 = listOf(
            KeySpec(shiftLabel, shiftDesc, KeyAction.Shift, weight = 1.4f, isModifierOrFunction = true)
        ) + listOf("z", "x", "c", "v", "b", "n", "m").map(::key) + listOf(
            KeySpec("⌫", "Backspace", KeyAction.Backspace, weight = 1.4f, isModifierOrFunction = true)
        )

        val row4 = listOf(
            KeySpec("123", "Switch to numbers", KeyAction.SwitchLayer(KeyboardLayer.NUMBERS), weight = 1.35f, isModifierOrFunction = true),
            KeySpec(",", "Comma", KeyAction.Character(","), weight = 0.9f),
            KeySpec(
                label = if (compactScreen) "Space" else "MacroFlow Space",
                accessibilityLabel = "Space bar",
                action = KeyAction.Space,
                weight = 3.8f
            ),
            KeySpec(".", "Period", KeyAction.Character("."), weight = 0.9f),
            KeySpec("↵", "Enter or submit", KeyAction.Enter, weight = 1.55f, isModifierOrFunction = true)
        )

        return listOf(row1, row2, row3, row4)
    }

    private fun buildNumberRows(compactScreen: Boolean): List<List<KeySpec>> {
        fun key(c: String, desc: String = c): KeySpec =
            KeySpec(c, desc, KeyAction.Character(c), weight = 1.0f)

        val row1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { key(it) }
        val row2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map { key(it) }
        val row3 = listOf(
            KeySpec("#+=", "More symbols", KeyAction.SwitchLayer(KeyboardLayer.SYMBOLS), weight = 1.4f, isModifierOrFunction = true)
        ) + listOf("*", "\"", "'", ":", ";", "!", "?").map { key(it) } + listOf(
            KeySpec("⌫", "Backspace", KeyAction.Backspace, weight = 1.4f, isModifierOrFunction = true)
        )
        val row4 = listOf(
            KeySpec("ABC", "Switch to letters", KeyAction.SwitchLayer(KeyboardLayer.ALPHA), weight = 1.35f, isModifierOrFunction = true),
            key(",", "Comma").copy(weight = 0.9f),
            KeySpec(if (compactScreen) "Space" else "Space", "Space bar", KeyAction.Space, weight = 3.8f),
            key(".", "Period").copy(weight = 0.9f),
            KeySpec("↵", "Enter or submit", KeyAction.Enter, weight = 1.55f, isModifierOrFunction = true)
        )
        return listOf(row1, row2, row3, row4)
    }

    private fun buildSymbolRows(compactScreen: Boolean): List<List<KeySpec>> {
        fun key(c: String, desc: String = c): KeySpec =
            KeySpec(c, desc, KeyAction.Character(c), weight = 1.0f)

        val row1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "{", "}").map { key(it) }
        val row2 = listOf("=", "[", "]", "\\", "<", ">", "^", "%", "_", "$").map { key(it) }
        val row3 = listOf(
            KeySpec("123", "Switch to numbers", KeyAction.SwitchLayer(KeyboardLayer.NUMBERS), weight = 1.4f, isModifierOrFunction = true)
        ) + listOf("(", ")", "-", "+", "&", "/", "*").map { key(it) } + listOf(
            KeySpec("⌫", "Backspace", KeyAction.Backspace, weight = 1.4f, isModifierOrFunction = true)
        )
        val row4 = listOf(
            KeySpec("ABC", "Switch to letters", KeyAction.SwitchLayer(KeyboardLayer.ALPHA), weight = 1.35f, isModifierOrFunction = true),
            key(",", "Comma").copy(weight = 0.9f),
            KeySpec(if (compactScreen) "Space" else "Space", "Space bar", KeyAction.Space, weight = 3.8f),
            key(".", "Period").copy(weight = 0.9f),
            KeySpec("↵", "Enter or submit", KeyAction.Enter, weight = 1.55f, isModifierOrFunction = true)
        )
        return listOf(row1, row2, row3, row4)
    }
}
