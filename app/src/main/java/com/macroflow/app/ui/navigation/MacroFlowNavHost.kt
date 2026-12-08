package com.macroflow.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.macroflow.app.ui.dashboard.HistoryRowCard
import com.macroflow.app.ui.theme.AmberWarning
import com.macroflow.app.ui.theme.EmeraldNominal
import com.macroflow.app.ui.theme.ObsidianBackground
import com.macroflow.app.ui.theme.SlateOutline
import com.macroflow.app.ui.theme.SlateSurface
import com.macroflow.app.ui.theme.TextSecondary
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.MacroFlowDestination

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroFlowAppShell(
    appContainer: AppContainer,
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

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val automationsState by automationsViewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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
        else -> TextSecondary
    }

    Scaffold(
        containerColor = ObsidianBackground,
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
                    containerColor = SlateSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SlateSurface) {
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
                StageScopeScreen(
                    title = "MacroFlow Keyboard",
                    stageLabel = "Scheduled for Stage 6 (:core:keyboard)",
                    summary = "Dedicated InputMethodService module supporting standard typing, custom macro keys, saved shortcuts, Enter/Tab/Esc/Ctrl/Alt, and arrow keys. Current IME enabled status: ${if (dashboardState.permissionSnapshot.isCustomKeyboardEnabled) "Enabled" else "Not Enabled"}."
                )
            }

            composable(MacroFlowDestination.HISTORY.route) {
                HistoryScreen(
                    history = dashboardState.allHistory,
                    onClearHistory = dashboardViewModel::clearHistory
                )
            }

            composable(MacroFlowDestination.SETTINGS.route) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "System Permissions & Safety",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Android requires explicit manual user consent in System Settings for Accessibility automation and Input Method keyboards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(appContainer.systemInspector.openAccessibilitySettingsIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Android Accessibility Settings")
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(appContainer.systemInspector.openInputMethodSettingsIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Android Keyboard & IME Settings")
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(appContainer.systemInspector.openApplicationDetailsIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open App Info & Battery Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    history: List<AutomationExecution>,
    onClearHistory: () -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Execution History",
                    style = MaterialTheme.typography.headlineMedium
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("Clear")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Text(
                        text = "No execution history recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(history, key = { it.id }) { entry ->
                HistoryRowCard(entry = entry)
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Execution History?") },
            text = { Text("Remove all persisted execution logs from DataStore?") },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    showClearConfirm = false
                }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StageScopeScreen(
    title: String,
    stageLabel: String,
    summary: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, SlateOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}
