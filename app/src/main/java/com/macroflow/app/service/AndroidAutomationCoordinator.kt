package com.macroflow.app.service

import android.content.Context
import androidx.core.content.ContextCompat
import com.macroflow.core.accessibility.AccessibilityAutomationExecutor
import com.macroflow.core.accessibility.AccessibilityServiceRegistry
import com.macroflow.core.automation.AndroidTimeProvider
import com.macroflow.core.automation.AutomationSchedulerContract
import com.macroflow.core.automation.AutomationSchedulerEngine
import com.macroflow.core.automation.RecoveryDecision
import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.ExecutionOutcome
import com.macroflow.core.system.AndroidSystemInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.UUID

class AndroidAutomationCoordinator(
    private val context: Context,
    private val repository: AutomationRepository,
    private val systemInspector: AndroidSystemInspector
) : AutomationSchedulerContract {

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var engineRef: AutomationSchedulerEngine? = null

    private val engine: AutomationSchedulerEngine = AutomationSchedulerEngine(
        repository = repository,
        executor = AccessibilityAutomationExecutor(
            accessibilityAccessor = AccessibilityServiceRegistry,
            isTargetInstalled = { pkg -> systemInspector.isPackageInstalled(pkg) },
            isExecutionCancelled = { engineRef?.isCancellationRequested() == true }
        ),
        timeProvider = AndroidTimeProvider(context),
        scope = coordinatorScope
    ).also { engineRef = it }

    override suspend fun startAutomation(profile: AutomationProfile): Boolean {
        val started = engine.start(profile)
        if (started) {
            tryStartForegroundService(profile)
        }
        return started
    }

    override suspend fun pauseAutomation() {
        engine.pause()
    }

    override suspend fun resumeAutomation() {
        engine.resume()
        val state = repository.currentRuntimeState()
        val profile = repository.currentProfiles().firstOrNull { it.id == state.selectedProfileId }
        if (profile != null) {
            tryStartForegroundService(profile)
        }
    }

    override suspend fun stopAutomation(isEmergency: Boolean) {
        engine.stop(isEmergency = isEmergency)
        context.stopService(AutomationForegroundService.startIntent(context))
    }

    override suspend fun recoverState(): RecoveryDecision {
        val decision = engine.recoverAfterProcessOrBoot()
        if (decision is RecoveryDecision.ResumeRunning) {
            val state = repository.currentRuntimeState()
            val profile = repository.currentProfiles().firstOrNull { it.id == state.selectedProfileId }
            if (profile != null) {
                tryStartForegroundService(profile)
            }
        }
        return decision
    }

    override suspend fun confirmRecoveryAndResume(): Boolean {
        val resumed = engine.confirmRecoveryAndResume()
        if (resumed) {
            val state = repository.currentRuntimeState()
            val profile = repository.currentProfiles().firstOrNull { it.id == state.selectedProfileId }
            if (profile != null) {
                tryStartForegroundService(profile)
            }
        }
        return resumed
    }

    override suspend fun dismissRecoveryAndReset() {
        engine.dismissRecoveryAndReset()
        context.stopService(AutomationForegroundService.startIntent(context))
    }

    private suspend fun tryStartForegroundService(profile: AutomationProfile) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                AutomationForegroundService.startIntent(context)
            )
        }.onFailure { err ->
            repository.appendHistory(
                AutomationExecution(
                    id = UUID.randomUUID().toString(),
                    timestampEpochMs = System.currentTimeMillis(),
                    profileId = profile.id,
                    profileName = profile.name,
                    targetPackageName = profile.targetApplication.packageName,
                    targetAppName = profile.targetApplication.displayName,
                    outcome = ExecutionOutcome.PERMISSION_MISSING,
                    message = "Android restricted starting foreground service from background (${err.javaClass.simpleName}). Open MacroFlow to resume visible execution.",
                    failureReason = err.javaClass.simpleName
                )
            )
        }
    }
}
