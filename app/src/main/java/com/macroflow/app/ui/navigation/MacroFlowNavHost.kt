package com.macroflow.app.ui.navigation

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.macroflow.app.AppContainer
import com.macroflow.app.ui.automations.AutomationsScreen
import com.macroflow.app.ui.automations.AutomationsViewModel
import com.macroflow.app.ui.dashboard.DashboardScreen
import com.macroflow.app.ui.dashboard.DashboardViewModel
import com.macroflow.app.ui.history.HistoryScreen
import com.macroflow.app.ui.keyboard.KeyboardScreen
import com.macroflow.app.ui.keyboard.KeyboardViewModel
import com.macroflow.app.ui.settings.SettingsScreen
import com.macroflow.app.ui.theme.AmberWarning
import com.macroflow.app.ui.theme.CrimsonEmergency
import com.macroflow.app.ui.theme.EmeraldNominal
import com.macroflow.app.ui.theme.LocalMacroFlowStyle
import com.macroflow.core.automation.HistoryLogExporter
import com.macroflow.core.model.AppCustomizationSettings
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.KeyboardCustomizationSettings
import com.macroflow.core.model.MacroFlowDestination
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroFlowAppShell(
    appContainer: AppContainer,
    appSettings: AppCustomizationSettings,
    onRequestNotificationPermission: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MacroFlowDestination.DASHBOARD.route

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.provideFactory(
            repository = appContainer.automationRepository,
            systemInspector = appContainer.systemInspector,
            scheduler = appContainer.automationCoordinator
        )
    )
    val automationsViewModel: AutomationsViewModel = viewModel(
        factory = AutomationsViewModel.provideFactory(
            repository = appContainer.automationRepository,
            systemInspector = appContainer.systemInspector
        )
    )
    val keyboardViewModel: KeyboardViewModel = viewModel(
        factory = KeyboardViewModel.provideFactory(
            keyboardRepository = appContainer.keyboardRepository,
            automationRepository = appContainer.automationRepository
        )
    )

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val automationsState by automationsViewModel.uiState.collectAsStateWithLifecycle()
    val keyboardState by keyboardViewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val style = LocalMacroFlowStyle.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    var exportStatusMessage by remember { mutableStateOf<String?>(null) }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri != null && content != null) {
            val writeResult = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                }
            }
            exportStatusMessage = if (writeResult.isSuccess) {
                "Execution logs exported cleanly."
            } else {
                "Export failed: ${writeResult.exceptionOrNull()?.localizedMessage ?: "I/O error"}"
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                dashboardViewModel.refreshSystemPermissions()
                automationsViewModel.refreshInstalledApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val statusColor = when (dashboardState.runtimeState.status) {
        AutomationStatus.RUNNING -> EmeraldNominal
        AutomationStatus.PAUSED -> AmberWarning
        AutomationStatus.ERROR -> CrimsonEmergency
        else -> style.secondaryTextColor
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = "MacroFlow logo",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "MacroFlow",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                },
                actions = {
                    Text(
                        text = dashboardState.runtimeState.status.displayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(
                        onClick = {
                            navController.navigate(MacroFlowDestination.SETTINGS.route) {
                                launchSingleTop = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings shortcut"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                MacroFlowDestination.entries.forEach { destination ->
                    val icon = when (destination) {
                        MacroFlowDestination.DASHBOARD -> Icons.Outlined.Dashboard
                        MacroFlowDestination.AUTOMATIONS -> Icons.Outlined.Schedule
                        MacroFlowDestination.KEYBOARD -> Icons.Outlined.Keyboard
                        MacroFlowDestination.HISTORY -> Icons.Outlined.History
                        MacroFlowDestination.SETTINGS -> Icons.Outlined.Settings
                    }
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.startDestinationId) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(icon, contentDescription = destination.label) },
                        label = { Text(destination.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MacroFlowDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(MacroFlowDestination.DASHBOARD.route) {
                DashboardScreen(
                    uiState = dashboardState,
                    onSelectProfile = dashboardViewModel::selectProfile,
                    onRestoreDefaults = dashboardViewModel::restoreDefaultProfiles,
                    onStartClick = dashboardViewModel::onStartClicked,
                    onPauseClick = dashboardViewModel::pauseAutomation,
                    onResumeClick = dashboardViewModel::resumeAutomation,
                    onStopClick = dashboardViewModel::stopAutomation,
                    onEmergencyStopClick = dashboardViewModel::emergencyStop,
                    onConfirmRecoveryResume = dashboardViewModel::confirmRecoveryResume,
                    onDismissRecoveryReset = dashboardViewModel::dismissRecoveryReset,
                    onDismissError = dashboardViewModel::dismissError,
                    onOpenAccessibilitySettings = {
                        context.startActivity(appContainer.systemInspector.openAccessibilitySettingsIntent())
                    },
                    onOpenKeyboardSettings = {
                        context.startActivity(appContainer.systemInspector.openInputMethodSettingsIntent())
                    },
                    onRequestNotificationSettings = onRequestNotificationPermission,
                    onAcceptDisclosure = dashboardViewModel::acceptDisclosureAndProceed,
                    onConfirmStart = dashboardViewModel::confirmStartAutomation,
                    onDismissDialogs = dashboardViewModel::dismissDialogs
                )
            }

            composable(MacroFlowDestination.AUTOMATIONS.route) {
                AutomationsScreen(
                    uiState = automationsState,
                    isTargetInstalled = automationsViewModel::isTargetInstalled,
                    onCreateClick = automationsViewModel::startCreateProfile,
                    onEditClick = automationsViewModel::startEditProfile,
                    onDuplicateClick = automationsViewModel::duplicateProfile,
                    onSelectClick = automationsViewModel::selectActiveProfile,
                    onToggleEnabled = automationsViewModel::toggleProfileEnabled,
                    onRequestDelete = automationsViewModel::requestDeleteProfile,
                    onConfirmDelete = automationsViewModel::confirmDeleteProfile,
                    onDismissDelete = automationsViewModel::dismissDeleteDialog,
                    onUpdateDraft = automationsViewModel::updateDraft,
                    onOpenAppPicker = automationsViewModel::openTargetAppPicker,
                    onCloseAppPicker = automationsViewModel::closeTargetAppPicker,
                    onSelectTargetApp = automationsViewModel::selectTargetApp,
                    onSaveDraft = automationsViewModel::saveDraft,
                    onCancelEditor = automationsViewModel::cancelEditor
                )
            }

            composable(MacroFlowDestination.KEYBOARD.route) {
                KeyboardScreen(
                    uiState = keyboardState,
                    permissionSnapshot = dashboardState.permissionSnapshot,
                    onOpenImeSettings = {
                        context.startActivity(appContainer.systemInspector.openInputMethodSettingsIntent())
                    },
                    onShowImePicker = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                    },
                    onUpdateScratchpad = keyboardViewModel::updateScratchpad,
                    onSelectCollection = keyboardViewModel::selectCollection,
                    onOpenCreateCollection = keyboardViewModel::openCreateCollectionDialog,
                    onOpenRenameCollection = keyboardViewModel::openRenameCollectionDialog,
                    onDeleteActiveCollection = keyboardViewModel::deleteActiveCollection,
                    onRestoreDefaults = keyboardViewModel::restoreDefaultCollections,
                    onCreateMacro = keyboardViewModel::startCreateMacro,
                    onEditMacro = keyboardViewModel::startEditMacro,
                    onDeleteMacro = keyboardViewModel::deleteMacro,
                    onMoveMacro = keyboardViewModel::moveMacro,
                    onUpdateMacroDraft = keyboardViewModel::updateMacroDraft,
                    onSaveMacroDraft = keyboardViewModel::saveMacroDraft,
                    onCancelMacroDraft = keyboardViewModel::cancelMacroEditor,
                    onDismissCollectionDialogs = keyboardViewModel::dismissCollectionDialogs,
                    onCreateCollection = keyboardViewModel::createCollection,
                    onRenameCollection = keyboardViewModel::renameActiveCollection,
                    onSetHeightPercent = keyboardViewModel::setHeightPercent,
                    onSetKeySizeScale = keyboardViewModel::setKeySizeScale,
                    onSetKeySpacingDp = keyboardViewModel::setKeySpacingDp,
                    onSetKeyCornerRadiusDp = keyboardViewModel::setKeyCornerRadiusDp,
                    onSetThemeMode = keyboardViewModel::setKeyboardTheme,
                    onSetShowMacroToolbar = keyboardViewModel::setShowMacroToolbar,
                    onSetHapticFeedback = keyboardViewModel::setHapticFeedback,
                    onSetSoundFeedback = keyboardViewModel::setSoundFeedback
                )
            }

            composable(MacroFlowDestination.HISTORY.route) {
                HistoryScreen(
                    history = dashboardState.allHistory,
                    profiles = dashboardState.profiles,
                    retentionLimit = dashboardState.historyRetentionLimit,
                    exportStatusMessage = exportStatusMessage,
                    onSetRetentionLimit = dashboardViewModel::setHistoryRetentionLimit,
                    onExportCsv = { entries ->
                        pendingExportContent = HistoryLogExporter.toCsv(entries)
                        exportDocumentLauncher.launch("macroflow-history.csv")
                    },
                    onExportText = { entries ->
                        pendingExportContent = HistoryLogExporter.toPlainText(entries)
                        exportDocumentLauncher.launch("macroflow-history.txt")
                    },
                    onClearHistory = dashboardViewModel::clearHistory
                )
            }

            composable(MacroFlowDestination.SETTINGS.route) {
                SettingsScreen(
                    appSettings = appSettings,
                    keyboardSettings = keyboardState.settings,
                    onUpdateAppSettings = { transform ->
                        scope.launch {
                            appContainer.uiPreferencesRepository.updateAppSettings(transform)
                        }
                    },
                    onUpdateKeyboardSettings = { transform: (KeyboardCustomizationSettings) -> KeyboardCustomizationSettings ->
                        scope.launch {
                            appContainer.keyboardRepository.updateSettings(transform)
                        }
                    },
                    onOpenAccessibilitySettings = {
                        context.startActivity(appContainer.systemInspector.openAccessibilitySettingsIntent())
                    },
                    onOpenInputMethodSettings = {
                        context.startActivity(appContainer.systemInspector.openInputMethodSettingsIntent())
                    },
                    onOpenNotificationSettings = onRequestNotificationPermission,
                    onOpenAppDetailsSettings = {
                        context.startActivity(appContainer.systemInspector.openApplicationDetailsIntent())
                    }
                )
            }
        }
    }
}
