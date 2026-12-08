package com.macroflow.core.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutEngineTest {

    @Test
    fun buildRows_alphaLowerAndUpperRespectShiftState() {
        val lower = KeyboardLayoutEngine.buildRows(
            layer = KeyboardLayer.ALPHA,
            shiftState = ShiftState.OFF,
            ctrlActive = false,
            altActive = false
        )
        assertEquals(5, lower.size) // Utility row + 4 keyboard rows
        assertEquals("q", lower[1].first().label)

        val upper = KeyboardLayoutEngine.buildRows(
            layer = KeyboardLayer.ALPHA,
            shiftState = ShiftState.SINGLE,
            ctrlActive = false,
            altActive = false
        )
        assertEquals("Q", upper[1].first().label)
    }

    @Test
    fun buildRows_numbersAndSymbolsContainDigitsAndModifiers() {
        val nums = KeyboardLayoutEngine.buildRows(
            layer = KeyboardLayer.NUMBERS,
            shiftState = ShiftState.OFF,
            ctrlActive = true,
            altActive = true
        )
        val utilityLabels = nums[0].map { it.label }
        assertTrue(utilityLabels.contains("Esc"))
        assertTrue(utilityLabels.contains("Tab"))
        assertTrue(utilityLabels.contains("CTRL*"))
        assertTrue(utilityLabels.contains("ALT*"))
        assertEquals("1", nums[1].first().label)

        val syms = KeyboardLayoutEngine.buildRows(
            layer = KeyboardLayer.SYMBOLS,
            shiftState = ShiftState.OFF,
            ctrlActive = false,
            altActive = false
        )
        assertEquals("~", syms[1].first().label)
    }

    @Test
    fun buildRows_compactScreenUsesCompactSpaceAndImeLabels() {
        val compact = KeyboardLayoutEngine.buildRows(
            layer = KeyboardLayer.ALPHA,
            shiftState = ShiftState.OFF,
            ctrlActive = false,
            altActive = false,
            compactScreen = true
        )
        val spaceKey = compact[4].first { it.action == KeyAction.Space }
        assertEquals("Space", spaceKey.label)
        assertEquals("🌐", compact[0].last().label)
    }
}
