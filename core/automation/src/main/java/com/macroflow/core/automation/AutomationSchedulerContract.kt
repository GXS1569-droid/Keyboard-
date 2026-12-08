package com.macroflow.core.automation

import com.macroflow.core.model.AutomationProfile

/**
 * Contract exposed by :core:automation to :app UI and Android ForegroundService layers.
 */
interface AutomationSchedulerContract {
    suspend fun startAutomation(profile: AutomationProfile): Boolean
    suspend fun pauseAutomation()
    suspend fun resumeAutomation()
    suspend fun stopAutomation(isEmergency: Boolean = false)
    suspend fun recoverState(): RecoveryDecision
    suspend fun confirmRecoveryAndResume(): Boolean = false
    suspend fun dismissRecoveryAndReset() {}
}
