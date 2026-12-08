package com.macroflow.keyboard

/**
 * Boundary marker and Stage 6 specification for the independent InputMethodService module.
 * The keyboard module operates independently from timed Accessibility automation.
 */
object KeyboardModuleInfo {
    const val STAGE_TARGET = 6
    const val IME_SERVICE_CLASS = "com.macroflow.keyboard.MacroFlowInputMethodService"
}
