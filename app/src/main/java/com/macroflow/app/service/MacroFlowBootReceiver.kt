package com.macroflow.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.macroflow.app.MacroFlowApplication
import com.macroflow.core.automation.RecoveryDecision
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.ExecutionOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

class MacroFlowBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? MacroFlowApplication ?: run {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val decision = app.container.automationCoordinator.recoverState()
                if (decision is RecoveryDecision.ResumeRunning && decision.missedWhileOffline) {
                    val state = app.container.automationRepository.currentRuntimeState()
                    app.container.automationRepository.appendHistory(
                        AutomationExecution(
                            id = UUID.randomUUID().toString(),
                            timestampEpochMs = System.currentTimeMillis(),
                            profileId = state.selectedProfileId,
                            profileName = "System Recovery",
                            targetPackageName = "",
                            outcome = ExecutionOutcome.STAGE_PENDING,
                            message = "Device restarted; deadline recalculated without replaying missed executions."
                        )
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
