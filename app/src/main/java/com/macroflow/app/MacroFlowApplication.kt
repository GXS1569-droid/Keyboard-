package com.macroflow.app

import android.app.Application
import com.macroflow.app.service.AndroidAutomationCoordinator
import com.macroflow.core.automation.AutomationSchedulerContract
import com.macroflow.core.datastore.AutomationRepository
import com.macroflow.core.datastore.DataStoreAutomationRepository
import com.macroflow.core.datastore.DataStoreKeyboardRepository
import com.macroflow.core.datastore.DataStoreUiPreferencesRepository
import com.macroflow.core.datastore.KeyboardRepository
import com.macroflow.core.datastore.UiPreferencesRepository
import com.macroflow.core.system.AndroidSystemInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val automationRepository: AutomationRepository = DataStoreAutomationRepository(application)
    val keyboardRepository: KeyboardRepository = DataStoreKeyboardRepository(application)
    val uiPreferencesRepository: UiPreferencesRepository = DataStoreUiPreferencesRepository(application)
    val systemInspector: AndroidSystemInspector = AndroidSystemInspector(application)
    val automationCoordinator: AutomationSchedulerContract = AndroidAutomationCoordinator(
        context = application,
        repository = automationRepository,
        systemInspector = systemInspector
    )
}

class MacroFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.automationCoordinator.recoverState()
        }
    }
}
