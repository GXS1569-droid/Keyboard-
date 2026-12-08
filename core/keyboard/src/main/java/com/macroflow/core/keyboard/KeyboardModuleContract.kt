package com.macroflow.core.keyboard

/**
 * Module boundary for MacroFlow's native InputMethodService keyboard.
 * Stage 6 will implement the standalone IME service, standard key layout,
 * modifier keys (Ctrl, Alt, Esc, Tab, Enter, Arrows), and macro insertion buttons here.
 */
data class KeyboardMacroSlot(
    val id: String,
    val label: String,
    val insertText: String
)

interface KeyboardModuleContract {
    fun supportedSpecialKeys(): List<String>
}
