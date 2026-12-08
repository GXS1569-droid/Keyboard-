package com.macroflow.automation

import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.AutomationStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for the Stage 3 Foreground Service & Timer Scheduler module.
 * Kept isolated from UI and Keyboard IME modules.
 */
interface AutomationSchedulerContract {
    val activeStatus: StateFlow<AutomationStatus>
    fun schedule(profile: AutomationProfile)
    fun pause()
    fun resume()
    fun cancelAll()
}
