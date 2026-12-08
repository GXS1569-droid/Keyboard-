package com.macroflow.app.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Dangerous
import androidx.compose.material.icons.outlined.ErrorOutline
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.macroflow.app.ui.theme.AmberWarning
import com.macroflow.app.ui.theme.CrimsonContainer
import com.macroflow.app.ui.theme.CrimsonEmergency
import com.macroflow.app.ui.theme.EmeraldNominal
import com.macroflow.app.ui.theme.LocalMacroFlowStyle
import com.macroflow.app.ui.theme.OnCrimsonContainer
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationHealthStatus
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionResult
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
    onConfirmRecoveryResume: () -> Unit,
    onDismissRecoveryReset: () -> Unit,
    onDismissError: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
    onRequestNotificationSettings: () -> Unit,
    onAcceptDisclosure: () -> Unit,
    onConfirmStart: () -> Unit,
    onDismissDialogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMacroFlowStyle.current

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
        contentPadding = PaddingValues(style.cardPadding),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing)
    ) {
        item {
            EmergencyStopBanner(
                isActive = uiState.canStop,
                cornerRadius = style.cardCornerRadius,
                onEmergencyStop = onEmergencyStopClick
            )
        }

        if (!uiState.bannerErrorMessage.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(style.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = CrimsonContainer),
                    border = BorderStroke(1.dp, CrimsonEmergency.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(style.cardPadding),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Error notice",
                                tint = OnCrimsonContainer
                            )
                            Text(
                                text = uiState.bannerErrorMessage,
                                color = OnCrimsonContainer,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        TextButton(onClick = onDismissError) {
                            Text("Dismiss", color = OnCrimsonContainer)
                        }
                    }
                }
            }
        }

        val recoveryPrompt = uiState.runtimeState.pendingRecoveryConfirmationReason
        if (!recoveryPrompt.isNullOrBlank()) {
            item {
                RecoveryConfirmationCard(
                    reason = recoveryPrompt,
                    onConfirmResume = onConfirmRecoveryResume,
                    onReset = onDismissRecoveryReset
                )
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
            MonitoringMetricsCard(uiState = uiState)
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
                    shape = RoundedCornerShape(style.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, style.borderColor)
                ) {
                    Column(modifier = Modifier.padding(style.cardPadding)) {
                        Text(
                            text = "No executions recorded yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Scheduled dispatches, insertion verification, submission statuses, pauses, and emergency stops will be logged here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = style.secondaryTextColor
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
                    "MacroFlow uses Android AccessibilityService strictly with your explicit permission to locate the message input field and submit text in the target app you select (such as ChatGPT). MacroFlow never logs private conversations, ignores password fields, and stops immediately when you press Pause or Stop."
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
                        text = "Text to insert: \"${profile.textToPaste}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Initial wait: ${profile.schedule.initialDelayAmount} ${profile.schedule.initialDelayUnit.label} · Submission: ${profile.behavior.submissionMethod.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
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
    cornerRadius: androidx.compose.ui.unit.Dp,
    onEmergencyStop: () -> Unit
) {
    Button(
        onClick = onEmergencyStop,
        shape = RoundedCornerShape(cornerRadius),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .semantics {
                contentDescription = if (isActive) {
                    "Emergency stop active automation immediately"
                } else {
                    "Emergency stop standby button"
                }
            },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isActive) CrimsonEmergency else CrimsonContainer,
            contentColor = if (isActive) Color.White else OnCrimsonContainer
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
private fun RecoveryConfirmationCard(
    reason: String,
    onConfirmResume: () -> Unit,
    onReset: () -> Unit
) {
    val style = LocalMacroFlowStyle.current
    Card(
        shape = RoundedCornerShape(style.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, AmberWarning)
    ) {
        Column(
            modifier = Modifier.padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Safe Recovery Confirmation Required",
                style = MaterialTheme.typography.titleMedium,
                color = AmberWarning
            )
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "MacroFlow paused automatic repetition to prevent sending duplicate messages. Confirm only after checking the target app.",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryTextColor
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stop & Reset")
                }
                Button(
                    onClick = onConfirmResume,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Confirm & Resume")
                }
            }
        }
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
    val style = LocalMacroFlowStyle.current
    val profile = uiState.selectedProfile
    val statusColor = when (uiState.runtimeState.status) {
        AutomationStatus.RUNNING -> EmeraldNominal
        AutomationStatus.PAUSED -> AmberWarning
        AutomationStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        AutomationStatus.ERROR -> CrimsonEmergency
        else -> style.secondaryTextColor
    }

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            style.surfaceGlassColor,
            MaterialTheme.colorScheme.primary.copy(alpha = if (style.isDark) 0.14f else 0.08f)
        )
    )

    Card(
        shape = RoundedCornerShape(style.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .background(heroBrush)
                .padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Automation Status",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        if (style.animationsEnabled) {
                            AnimatedContent(
                                targetState = uiState.runtimeState.status,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "status_transition"
                            ) { state ->
                                Text(
                                    text = state.displayLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = statusColor
                                )
                            }
                        } else {
                            Text(
                                text = uiState.runtimeState.status.displayLabel,
                                style = MaterialTheme.typography.titleLarge,
                                color = statusColor
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = uiState.countdownLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    Text(
                        text = uiState.countdownFormatted,
                        fontSize = 26.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    uiState.nextExecutionClockText?.let { clock ->
                        Text(
                            text = "at $clock",
                            style = MaterialTheme.typography.labelMedium,
                            color = style.mutedTextColor
                        )
                    }
                }
            }

            HorizontalDivider(color = style.borderColor)

            if (profile != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Profile: ${profile.name}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Target: ${profile.targetApplication.displayName} · ${profile.targetApplication.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    Text(
                        text = "Configured text: \"${profile.textToPaste}\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = style.secondaryTextColor
                    )
                    Text(
                        text = "Repeat: every ${profile.schedule.repeatIntervalAmount} ${profile.schedule.repeatIntervalUnit.label} · Completed: ${uiState.runtimeState.completedRepetitions} · Remaining: ${uiState.remainingRepetitionsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    if (!uiState.lastExecutionSummary.isNullOrBlank()) {
                        Text(
                            text = "Last execution: ${uiState.lastExecutionSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = style.mutedTextColor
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
                        color = style.secondaryTextColor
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
private fun MonitoringMetricsCard(uiState: DashboardUiState) {
    val style = LocalMacroFlowStyle.current
    val runtime = uiState.runtimeState
    val healthColor = when (uiState.healthStatus) {
        AutomationHealthStatus.HEALTHY -> EmeraldNominal
        AutomationHealthStatus.ATTENTION_NEEDED -> AmberWarning
        AutomationHealthStatus.ERROR -> CrimsonEmergency
        AutomationHealthStatus.STANDBY -> style.secondaryTextColor
    }
    val totalAttempts = runtime.successfulExecutionsCount + runtime.failedExecutionsCount

    Card(
        shape = RoundedCornerShape(style.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, style.borderColor)
    ) {
        Column(
            modifier = Modifier.padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Execution Monitoring",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = healthColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = uiState.healthStatus.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = healthColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "Total",
                    value = totalAttempts.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Successful",
                    value = runtime.successfulExecutionsCount.toString(),
                    accent = EmeraldNominal,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Failed",
                    value = runtime.failedExecutionsCount.toString(),
                    accent = if (runtime.failedExecutionsCount > 0) CrimsonEmergency else style.secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Scheduler Service: ${if (uiState.schedulerServiceActive) "Foreground Active" else "Standby"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.schedulerServiceActive) EmeraldNominal else style.secondaryTextColor
                )
                Text(
                    text = "History entries: ${uiState.allHistory.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = style.mutedTextColor
                )
            }

            AnimatedVisibility(visible = !runtime.lastSuccessfulSummary.isNullOrBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldNominal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Last success${uiState.lastSuccessfulTimeFormatted?.let { " ($it)" } ?: ""}: ${runtime.lastSuccessfulSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                }
            }

            if (!runtime.lastFailureReason.isNullOrBlank()) {
                Text(
                    text = "Last failure reason: ${runtime.lastFailureReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonEmergency
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val style = LocalMacroFlowStyle.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = style.subtleSurfaceColor,
        border = BorderStroke(1.dp, style.borderColor)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 20.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = style.secondaryTextColor
            )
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
    val style = LocalMacroFlowStyle.current
    val snap = uiState.permissionSnapshot
    val targetLabel = uiState.selectedProfile?.targetApplication?.displayName ?: "ChatGPT Android App"

    Card(
        shape = RoundedCornerShape(style.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = style.subtleSurfaceColor),
        border = BorderStroke(1.dp, style.borderColor)
    ) {
        Column(
            modifier = Modifier.padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Android Readiness & Permissions",
                style = MaterialTheme.typography.titleMedium
            )
            PermissionStatusRow(
                label = targetLabel,
                statusText = if (snap.isTargetAppInstalled) "Installed" else "Not Detected",
                isReady = snap.isTargetAppInstalled,
                actionLabel = null,
                onAction = null
            )
            PermissionStatusRow(
                label = "Accessibility Service (Manual Opt-In)",
                statusText = if (snap.isAccessibilityServiceEnabled) "Enabled" else "Required for Live Entry",
                isReady = snap.isAccessibilityServiceEnabled,
                actionLabel = "Open Settings",
                onAction = onOpenAccessibilitySettings
            )
            PermissionStatusRow(
                label = "MacroFlow Keyboard IME",
                statusText = when {
                    snap.isCustomKeyboardSelected -> "Enabled & Selected"
                    snap.isCustomKeyboardEnabled -> "Enabled (Not Default)"
                    else -> "Not Enabled"
                },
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
    val style = LocalMacroFlowStyle.current
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val timeString = formatter.format(Date(entry.timestampEpochMs))
    val shortId = entry.id.take(8)

    Card(
        shape = RoundedCornerShape(style.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, style.borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.profileName} · ${entry.outcome.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$timeString · #$shortId",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = style.mutedTextColor
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryTextColor
            )
            if (entry.insertionResult != InsertionResult.NOT_REQUESTED ||
                entry.submissionResult != SubmissionResult.NOT_REQUESTED ||
                entry.durationMs > 0L
            ) {
                Text(
                    text = "Insert: ${entry.insertionResult.label} · Submit: ${entry.submissionResult.label} · ${entry.durationMs}ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = style.mutedTextColor
                )
            }
            if (!entry.failureReason.isNullOrBlank()) {
                Text(
                    text = "Failure detail: ${entry.failureReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonEmergency
                )
            }
            if (!entry.recoveryHint.isNullOrBlank()) {
                Text(
                    text = "Recovery: ${entry.recoveryHint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning
                )
            }
        }
    }
}
