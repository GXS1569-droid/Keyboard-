package com.macroflow.app.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dangerous
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.macroflow.app.ui.theme.AmberWarning
import com.macroflow.app.ui.theme.CrimsonContainer
import com.macroflow.app.ui.theme.CrimsonEmergency
import com.macroflow.app.ui.theme.EmeraldNominal
import com.macroflow.app.ui.theme.OnCrimsonContainer
import com.macroflow.app.ui.theme.SlateOutline
import com.macroflow.app.ui.theme.SlateSurface
import com.macroflow.app.ui.theme.SlateSurfaceElevated
import com.macroflow.app.ui.theme.TextMuted
import com.macroflow.app.ui.theme.TextSecondary
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onSelectProfile: (String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onStopClick: () -> Unit,
    onEmergencyStopClick: () -> Unit,
    onDismissError: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
    onRequestNotificationSettings: () -> Unit,
    onAcceptDisclosure: () -> Unit,
    onConfirmStart: () -> Unit,
    onDismissDialogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isLoading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            EmergencyStopBanner(
                isActive = uiState.canStop,
                onEmergencyStop = onEmergencyStopClick
            )
        }

        if (!uiState.bannerErrorMessage.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonContainer),
                    border = BorderStroke(1.dp, CrimsonEmergency.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.bannerErrorMessage,
                            color = OnCrimsonContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text("Dismiss", color = OnCrimsonContainer)
                        }
                    }
                }
            }
        }

        if (uiState.profiles.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.profiles.forEach { profile ->
                        FilterChip(
                            selected = profile.id == uiState.selectedProfile?.id,
                            onClick = { onSelectProfile(profile.id) },
                            label = { Text(profile.name, maxLines = 1) }
                        )
                    }
                }
            }
        }

        item {
            StatusAndCountdownCard(
                uiState = uiState,
                onRestoreDefaults = onRestoreDefaults,
                onStartClick = onStartClick,
                onPauseClick = onPauseClick,
                onResumeClick = onResumeClick,
                onStopClick = onStopClick
            )
        }

        item {
            PermissionReadinessCard(
                uiState = uiState,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenKeyboardSettings = onOpenKeyboardSettings,
                onRequestNotificationSettings = onRequestNotificationSettings
            )
        }

        item {
            Text(
                text = "Recent Execution History",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (uiState.recentHistory.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "No executions recorded yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Execution attempts, pauses, permission blocks, and emergency stops will be logged here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(uiState.recentHistory, key = { it.id }) { entry ->
                HistoryRowCard(entry = entry)
            }
        }
    }

    if (uiState.showAccessibilityDisclosureDialog) {
        AlertDialog(
            onDismissRequest = onDismissDialogs,
            title = { Text("Accessibility Service Disclosure") },
            text = {
                Text(
                    "MacroFlow uses Android AccessibilityService strictly with your explicit permission to locate the message input field and submit text in the target app you select (such as ChatGPT). MacroFlow does not collect personal data, log passwords, or run silent background actions."
                )
            },
            confirmButton = {
                Button(onClick = onAcceptDisclosure) {
                    Text("I Understand, Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDialogs) {
                    Text("Cancel")
                }
            }
        )
    }

    if (uiState.showStartConfirmationDialog && uiState.selectedProfile != null) {
        val profile = uiState.selectedProfile
        AlertDialog(
            onDismissRequest = onDismissDialogs,
            title = { Text("Confirm Automation Start") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verify the exact target application and text before arming:")
                    Text(
                        text = "Target: ${profile.targetApplication.displayName} (${profile.targetApplication.packageName})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Text to paste: \"${profile.textToPaste}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Initial wait: ${profile.schedule.initialDelayAmount} ${profile.schedule.initialDelayUnit.label} · Auto-submit: ${if (profile.autoSubmit) "Enabled" else "Paste only"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = onConfirmStart) {
                    Text("Arm Automation")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDialogs) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EmergencyStopBanner(
    isActive: Boolean,
    onEmergencyStop: () -> Unit
) {
    Button(
        onClick = onEmergencyStop,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isActive) CrimsonEmergency else CrimsonContainer,
            contentColor = if (isActive) MaterialTheme.colorScheme.onPrimary else OnCrimsonContainer
        )
    ) {
        Icon(Icons.Outlined.Dangerous, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (isActive) "EMERGENCY STOP" else "EMERGENCY STOP (STANDBY)",
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StatusAndCountdownCard(
    uiState: DashboardUiState,
    onRestoreDefaults: () -> Unit,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onStopClick: () -> Unit
) {
    val profile = uiState.selectedProfile
    val statusColor = when (uiState.runtimeState.status) {
        AutomationStatus.RUNNING -> EmeraldNominal
        AutomationStatus.PAUSED -> AmberWarning
        AutomationStatus.ERROR -> CrimsonEmergency
        else -> TextSecondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Automation Status",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = uiState.runtimeState.status.displayLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = statusColor
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = uiState.countdownLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = uiState.countdownFormatted,
                        fontSize = 24.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = SlateOutline)

            if (profile != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Profile: ${profile.name}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Target: ${profile.targetApplication.displayName} · ${profile.targetApplication.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Configured text: \"${profile.textToPaste}\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondary
                    )
                    Text(
                        text = "Repeat: every ${profile.schedule.repeatIntervalAmount} ${profile.schedule.repeatIntervalUnit.label} · Completed: ${uiState.runtimeState.completedRepetitions} · Remaining: ${uiState.remainingRepetitionsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (!uiState.lastExecutionSummary.isNullOrBlank()) {
                        Text(
                            text = "Last execution: ${uiState.lastExecutionSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No automation profiles saved",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Create a profile in Automations or restore the default ChatGPT profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(onClick = onRestoreDefaults) {
                        Text("Restore Default Profile")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.canResume) {
                    Button(
                        onClick = onResumeClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume")
                    }
                } else {
                    Button(
                        onClick = onStartClick,
                        enabled = uiState.canStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start")
                    }
                }

                OutlinedButton(
                    onClick = onPauseClick,
                    enabled = uiState.canPause,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pause")
                }

                OutlinedButton(
                    onClick = onStopClick,
                    enabled = uiState.canStop,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stop")
                }
            }
        }
    }
}

@Composable
private fun PermissionReadinessCard(
    uiState: DashboardUiState,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
    onRequestNotificationSettings: () -> Unit
) {
    val snap = uiState.permissionSnapshot
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceElevated),
        border = BorderStroke(1.dp, SlateOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Android Readiness & Manual Permissions",
                style = MaterialTheme.typography.titleMedium
            )
            PermissionStatusRow(
                label = "ChatGPT Android App",
                statusText = if (snap.isTargetAppInstalled) "Installed" else "Not Detected",
                isReady = snap.isTargetAppInstalled,
                actionLabel = null,
                onAction = null
            )
            PermissionStatusRow(
                label = "Accessibility Service (Manual Opt-In)",
                statusText = if (snap.isAccessibilityServiceEnabled) "Enabled" else "Required for Stage 4+",
                isReady = snap.isAccessibilityServiceEnabled,
                actionLabel = "Open Settings",
                onAction = onOpenAccessibilitySettings
            )
            PermissionStatusRow(
                label = "MacroFlow Keyboard IME (Stage 6)",
                statusText = if (snap.isCustomKeyboardEnabled) "Enabled" else "Not Enabled",
                isReady = snap.isCustomKeyboardEnabled,
                actionLabel = "IME Settings",
                onAction = onOpenKeyboardSettings
            )
            PermissionStatusRow(
                label = "Ongoing Status Notifications",
                statusText = if (snap.areNotificationsAllowed) "Allowed" else "Grant Permission",
                isReady = snap.areNotificationsAllowed,
                actionLabel = "Configure",
                onAction = onRequestNotificationSettings
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    statusText: String,
    isReady: Boolean,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isReady) EmeraldNominal else AmberWarning
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun HistoryRowCard(entry: AutomationExecution) {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val timeString = formatter.format(Date(entry.timestampEpochMs))

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateOutline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${entry.profileName} · ${entry.outcome.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = timeString,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
