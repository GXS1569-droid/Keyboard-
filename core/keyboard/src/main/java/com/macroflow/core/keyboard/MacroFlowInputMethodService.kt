package com.macroflow.core.keyboard

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.macroflow.core.datastore.DataStoreAutomationRepository
import com.macroflow.core.datastore.DataStoreKeyboardRepository
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.KeyboardCustomizationSettings
import com.macroflow.core.model.KeyboardMacroButton
import com.macroflow.core.model.KeyboardMacroCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Native Android InputMethodService for MacroFlow Keyboard.
 * - Keeps manual keyboard input completely separate from timed background automation.
 * - Never logs, uploads, or stores typed text or password inputs.
 * - Respects Android password field flags and validates InputConnection before committing text.
 */
class MacroFlowInputMethodService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observationJob: Job? = null

    private lateinit var keyboardRepository: DataStoreKeyboardRepository
    private lateinit var automationRepository: DataStoreAutomationRepository

    private var keyboardView: MacroFlowKeyboardView? = null

    private var latestSettings = KeyboardCustomizationSettings()
    private var latestCollections: List<KeyboardMacroCollection> = emptyList()
    private var latestActiveCollectionId: String = ""
    private var latestProfiles: List<AutomationProfile> = emptyList()

    private val controller by lazy {
        InputConnectionController(
            target = AndroidImeInputTarget(
                inputConnectionProvider = { currentInputConnection },
                editorInfoProvider = { currentInputEditorInfo }
            )
        )
    }

    override fun onCreate() {
        super.onCreate()
        keyboardRepository = DataStoreKeyboardRepository(applicationContext)
        automationRepository = DataStoreAutomationRepository(applicationContext)
        startObservingRepositories()
    }

    override fun onCreateInputView(): View {
        val view = MacroFlowKeyboardView(
            context = this,
            onKeyAction = ::handleKeyAction,
            onMacroTap = ::handleMacroTap,
            onProfileTap = ::handleProfileTap,
            onCycleCollection = ::handleCycleCollection,
            onOpenDashboard = ::openMacroFlowDashboard
        )
        keyboardView = view
        syncViewState()
        return view
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        controller.resetTransientModifiers()
        syncViewState()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        syncViewState()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        controller.resetTransientModifiers()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        controller.resetTransientModifiers()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncViewState()
    }

    override fun onDestroy() {
        observationJob?.cancel()
        serviceScope.cancel()
        keyboardView = null
        super.onDestroy()
    }

    private fun startObservingRepositories() {
        if (observationJob?.isActive == true) return
        observationJob = serviceScope.launch {
            combine(
                keyboardRepository.customizationSettings,
                keyboardRepository.collections,
                keyboardRepository.activeCollectionId,
                automationRepository.profiles
            ) { settings, collections, activeId, profiles ->
                RepoSnapshot(settings, collections, activeId, profiles)
            }.collectLatest { snap ->
                latestSettings = snap.settings
                latestCollections = snap.collections
                latestActiveCollectionId = snap.activeId
                latestProfiles = snap.profiles.filter { it.isEnabled }
                syncViewState()
            }
        }
    }

    private fun handleKeyAction(action: KeyAction) {
        if (action == KeyAction.SwitchIme) {
            switchToNextKeyboard()
            return
        }
        controller.handleKeyAction(action)
        syncViewState()
    }

    private fun handleMacroTap(macro: KeyboardMacroButton) {
        controller.insertMacro(macro)
        syncViewState()
    }

    private fun handleProfileTap(profile: AutomationProfile) {
        controller.insertAutomationProfileText(profile)
        syncViewState()
    }

    private fun handleCycleCollection() {
        if (latestCollections.size <= 1) return
        val idx = latestCollections.indexOfFirst { it.id == latestActiveCollectionId }
        val next = latestCollections[(idx + 1) % latestCollections.size]
        serviceScope.launch {
            keyboardRepository.selectCollection(next.id)
        }
    }

    private fun switchToNextKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!switchToNextInputMethod(false)) {
                imm?.showInputMethodPicker()
            }
        } else {
            @Suppress("DEPRECATION")
            val token = window?.window?.attributes?.token
            @Suppress("DEPRECATION")
            if (token == null || imm?.switchToNextInputMethod(token, false) != true) {
                imm?.showInputMethodPicker()
            }
        }
    }

    private fun openMacroFlowDashboard() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { startActivity(launchIntent) }
    }

    private fun syncViewState() {
        val desc = controller.currentDescriptor()
        keyboardView?.updateState(
            settings = latestSettings,
            collections = latestCollections,
            activeCollectionId = latestActiveCollectionId,
            savedProfiles = latestProfiles,
            layer = controller.layer,
            shiftState = controller.shiftState,
            ctrlActive = controller.ctrlActive,
            altActive = controller.altActive,
            isPasswordProtected = desc.isPasswordField,
            isEditableConnection = desc.isEditable
        )
    }

    private data class RepoSnapshot(
        val settings: KeyboardCustomizationSettings,
        val collections: List<KeyboardMacroCollection>,
        val activeId: String,
        val profiles: List<AutomationProfile>
    )
}
