package com.macroflow.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MacroFlowInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun dashboardAndFiveTabNavigation_displaysCoreControlsAndGuidance() {
        composeRule.onNodeWithText("MacroFlow").assertIsDisplayed()
        composeRule.onNodeWithText("EMERGENCY STOP (STANDBY)").assertIsDisplayed()
        composeRule.onNodeWithText("Android Readiness & Permissions").assertIsDisplayed()
        composeRule.onNodeWithText("Pause").assertIsNotEnabled()
        composeRule.onNodeWithText("Stop").assertIsNotEnabled()

        composeRule.onNodeWithText("Automations").performClick()
        composeRule.onNodeWithText("Automation Profiles").assertIsDisplayed()
        composeRule.onNodeWithText("New Profile").performClick()
        composeRule.onNodeWithText("Create Automation Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Keyboard").performClick()
        composeRule.onNodeWithText("MacroFlow Native Keyboard (IME)").assertIsDisplayed()
        composeRule.onNodeWithText("Macro Collections").assertIsDisplayed()

        composeRule.onNodeWithText("History").performClick()
        composeRule.onNodeWithText("Execution History").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Settings shortcut").performClick()
        composeRule.onNodeWithText("Customization & System Settings").assertIsDisplayed()
    }
}
