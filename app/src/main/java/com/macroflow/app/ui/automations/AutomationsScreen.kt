package com.macroflow.app.ui.automations

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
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
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.IntervalUnit
import com.macroflow.core.model.TargetApplication
import com.macroflow.core.system.InstalledTargetApp

private val PREDEFINED_COMMANDS = listOf(
    "Continue",
    "Summarize progress so far",
    "Proceed to the next step",
    "Check for errors and fix them"
)

@Composable
fun AutomationsScreen(
    uiState: AutomationsUiState,
    isTargetInstalled: (String) -> Boolean,
    onCreateClick: () -> Unit,
    onEditClick: (AutomationProfile) -> Unit,
    onDuplicateClick: (String) -> Unit,
    onSelectClick: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onRequestDelete: (AutomationProfile) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onUpdateDraft: ((ProfileDraft) -> ProfileDraft) -> Unit,
    onOpenAppPicker: () -> Unit,
    onCloseAppPicker: () -> Unit,
    onSelectTargetApp: (TargetApplication) -> Unit,
    onSaveDraft: () -> Unit,
    onCancelEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeDraft = uiState.activeDraft

    if (activeDraft != null) {
        ProfileEditorView(
            draft = activeDraft,
            validationErrors = uiState.validationErrors,
            compatibleApps = uiState.compatibleApps,
            isTargetInstalled = isTargetInstalled(activeDraft.targetApplication.packageName),
            onUpdateDraft = onUpdateDraft,
            onOpenAppPicker = onOpenAppPicker,
            onSave = onSaveDraft,
            onCancel = onCancelEditor,
            modifier = modifier
        )
    } else {
        ProfileManagerListView(
            uiState = uiState,
            isTargetInstalled = isTargetInstalled,
            onCreateClick = onCreateClick,
            onEditClick = onEditClick,
            onDuplicateClick = onDuplicateClick,
            onSelectClick = onSelectClick,
            onToggleEnabled = onToggleEnabled,
            onRequestDelete = onRequestDelete,
            modifier = modifier
        )
    }

    if (uiState.showAppPickerDialog) {
        TargetAppPickerDialog(
            apps = uiState.compatibleApps,
            isLoading = uiState.isLoadingApps,
            selectedPackage = activeDraft?.targetApplication?.packageName,
            onSelectApp = onSelectTargetApp,
            onDismiss = onCloseAppPicker
        )
    }

    uiState.profilePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("Delete Profile?") },
            text = {
                Text("Delete \"${target.name}\"? This permanently removes its saved configuration from DataStore.")
            },
            confirmButton = {
                Button(onClick = onConfirmDelete) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDelete) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfileManagerListView(
    uiState: AutomationsUiState,
    isTargetInstalled: (String) -> Boolean,
    onCreateClick: () -> Unit,
    onEditClick: (AutomationProfile) -> Unit,
    onDuplicateClick: (String) -> Unit,
    onSelectClick: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onRequestDelete: (AutomationProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Automation Profiles",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${uiState.profiles.size} saved · persisted via DataStore",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Button(onClick = onCreateClick) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Profile")
                }
            }
        }

        if (uiState.profiles.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, SlateOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No automation profiles configured",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Create your first profile for ChatGPT or another installed app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(onClick = onCreateClick) {
                            Text("Create First Profile")
                        }
                    }
                }
            }
        } else {
            items(uiState.profiles, key = { it.id }) { profile ->
                val isSelected = profile.id == uiState.selectedProfileId
                val appInstalled = isTargetInstalled(profile.targetApplication.packageName)
                val appIcon = uiState.compatibleApps
                    .firstOrNull { it.target.packageName == profile.targetApplication.packageName }
                    ?.icon

                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else SlateOutline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppIconThumbnail(icon = appIcon)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${profile.targetApplication.displayName} · ${if (appInstalled) "Installed" else "Unavailable"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (appInstalled) TextSecondary else AmberWarning
                                    )
                                }
                            }
                            Switch(
                                checked = profile.isEnabled,
                                onCheckedChange = { onToggleEnabled(profile.id, it) }
                            )
                        }

                        Text(
                            text = "\"${profile.textToPaste}\"",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary,
                            maxLines = 2
                        )

                        Text(
                            text = buildScheduleSummary(profile),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onSelectClick(profile.id) },
                                enabled = profile.isEnabled
                            ) {
                                Text(if (isSelected) "Active" else "Set Active")
                            }
                            OutlinedButton(onClick = { onEditClick(profile) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit")
                            }
                            IconButton(onClick = { onDuplicateClick(profile.id) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate profile")
                            }
                            IconButton(onClick = { onRequestDelete(profile) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete profile")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorView(
    draft: ProfileDraft,
    validationErrors: List<String>,
    compatibleApps: List<InstalledTargetApp>,
    isTargetInstalled: Boolean,
    onUpdateDraft: ((ProfileDraft) -> ProfileDraft) -> Unit,
    onOpenAppPicker: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIcon = compatibleApps
        .firstOrNull { it.target.packageName == draft.targetApplication.packageName }
        ?.icon

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (draft.existingId == null) "Create Automation Profile" else "Edit Automation Profile",
                    style = MaterialTheme.typography.headlineMedium
                )
                Switch(
                    checked = draft.isEnabled,
                    onCheckedChange = { checked -> onUpdateDraft { it.copy(isEnabled = checked) } }
                )
            }
        }

        if (validationErrors.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonContainer),
                    border = BorderStroke(1.dp, CrimsonEmergency.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Please fix the following settings:",
                            style = MaterialTheme.typography.titleMedium,
                            color = OnCrimsonContainer
                        )
                        validationErrors.forEach { error ->
                            Text(
                                text = "• $error",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnCrimsonContainer
                            )
                        }
                    }
                }
            }
        }

        // Section 1: Profile Name & Custom Text
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Profile & Custom Text", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { value -> onUpdateDraft { it.copy(name = value) } },
                        label = { Text("Profile Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Quick Command Presets",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PREDEFINED_COMMANDS.forEach { preset ->
                            FilterChip(
                                selected = draft.textToPaste == preset,
                                onClick = { onUpdateDraft { it.copy(textToPaste = preset) } },
                                label = { Text(preset, maxLines = 1) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.textToPaste,
                        onValueChange = { value -> onUpdateDraft { it.copy(textToPaste = value) } },
                        label = { Text("Text or Command to Paste (exact, multiline supported)") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateSurfaceElevated),
                        border = BorderStroke(1.dp, SlateOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Exact Output Preview (${draft.textToPaste.length} chars · ${draft.textToPaste.lines().size} lines)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = if (draft.textToPaste.isEmpty()) "<empty>" else draft.textToPaste,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Target Application
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Target Application", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconThumbnail(icon = selectedIcon)
                            Column {
                                Text(
                                    text = draft.targetApplication.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = draft.targetApplication.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary
                                )
                                Text(
                                    text = if (isTargetInstalled) "Installed on device" else "Target app not installed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isTargetInstalled) EmeraldNominal else AmberWarning
                                )
                            }
                        }
                        OutlinedButton(onClick = onOpenAppPicker) {
                            Text("Change")
                        }
                    }
                    if (!draft.targetApplication.isChatGptDefault) {
                        Text(
                            text = "Note: Input-field detection is tuned for ChatGPT Android. Other apps may use custom UI trees that cannot be reliably automated.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning
                        )
                    }
                }
            }
        }

        // Section 3: Timing Configuration
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Timing & Repeat Configuration", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draft.initialDelayInput,
                            onValueChange = { v -> onUpdateDraft { it.copy(initialDelayInput = v) } },
                            label = { Text("Initial Delay") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        UnitSelectorRow(
                            selected = draft.initialDelayUnit,
                            onSelect = { u -> onUpdateDraft { it.copy(initialDelayUnit = u) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draft.repeatIntervalInput,
                            onValueChange = { v -> onUpdateDraft { it.copy(repeatIntervalInput = v) } },
                            label = { Text("Repeat Interval") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        UnitSelectorRow(
                            selected = draft.repeatIntervalUnit,
                            onSelect = { u -> onUpdateDraft { it.copy(repeatIntervalUnit = u) } }
                        )
                    }

                    ToggleRow(
                        label = "Unlimited Repetitions",
                        subtitle = "Repeat until stopped manually or target app becomes unreachable",
                        checked = draft.unlimitedRepetitions,
                        onCheckedChange = { checked ->
                            onUpdateDraft { it.copy(unlimitedRepetitions = checked) }
                        }
                    )

                    if (!draft.unlimitedRepetitions) {
                        OutlinedTextField(
                            value = draft.maxRepetitionsInput,
                            onValueChange = { v -> onUpdateDraft { it.copy(maxRepetitionsInput = v) } },
                            label = { Text("Maximum Repetition Count") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider(color = SlateOutline)

                    ToggleRow(
                        label = "Optional Active Time Window (24h)",
                        subtitle = "Restrict scheduled runs between start and end hours",
                        checked = draft.activeWindowEnabled,
                        onCheckedChange = { checked ->
                            onUpdateDraft { it.copy(activeWindowEnabled = checked) }
                        }
                    )

                    if (draft.activeWindowEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = draft.startHourInput,
                                onValueChange = { v -> onUpdateDraft { it.copy(startHourInput = v.take(2)) } },
                                label = { Text("Start HH") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.startMinuteInput,
                                onValueChange = { v -> onUpdateDraft { it.copy(startMinuteInput = v.take(2)) } },
                                label = { Text("Start MM") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.endHourInput,
                                onValueChange = { v -> onUpdateDraft { it.copy(endHourInput = v.take(2)) } },
                                label = { Text("End HH") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.endMinuteInput,
                                onValueChange = { v -> onUpdateDraft { it.copy(endMinuteInput = v.take(2)) } },
                                label = { Text("End MM") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Automation Behavior
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Automation Behavior", style = MaterialTheme.typography.titleMedium)

                    ToggleRow(
                        label = "Activate Target App Automatically",
                        subtitle = "Launch/bring the selected target app to foreground before entry",
                        checked = draft.activateTargetAppBeforeEntry,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(activateTargetAppBeforeEntry = c) } }
                    )
                    ToggleRow(
                        label = "Paste Text Automatically",
                        subtitle = "Insert configured text into the focused input field",
                        checked = draft.pasteAutomatically,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(pasteAutomatically = c) } }
                    )
                    ToggleRow(
                        label = "Preserve Existing Text",
                        subtitle = "Append configured text without overwriting existing composer text",
                        checked = draft.preserveExistingText,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(preserveExistingText = c) } }
                    )
                    ToggleRow(
                        label = "Submit After Insertion",
                        subtitle = "Automatically press Send or Enter after inserting text",
                        checked = draft.pressEnterAfterPaste,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(pressEnterAfterPaste = c) } }
                    )

                    if (draft.pressEnterAfterPaste) {
                        Text(
                            text = "Submission Method",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.macroflow.core.model.SubmissionMethod.entries
                                .filter { it != com.macroflow.core.model.SubmissionMethod.PASTE_ONLY }
                                .forEach { method ->
                                    FilterChip(
                                        selected = draft.submissionMethod == method,
                                        onClick = { onUpdateDraft { it.copy(submissionMethod = method) } },
                                        label = { Text(method.label, maxLines = 1) }
                                    )
                                }
                        }
                    }

                    ToggleRow(
                        label = "Repeat Automatically",
                        subtitle = "Continue schedule after the initial execution",
                        checked = draft.repeatAutomatically,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(repeatAutomatically = c) } }
                    )
                    OutlinedTextField(
                        value = draft.pauseBetweenInput,
                        onValueChange = { v -> onUpdateDraft { it.copy(pauseBetweenInput = v) } },
                        label = { Text("Pause Between Executions (seconds)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ToggleRow(
                        label = "Stop When Target App Unreachable",
                        subtitle = "Abort safely instead of submitting to another foreground app",
                        checked = draft.stopWhenTargetUnreachable,
                        onCheckedChange = { c -> onUpdateDraft { it.copy(stopWhenTargetUnreachable = c) } }
                    )
                }
            }
        }

        // Save / Cancel Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Profile")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun UnitSelectorRow(
    selected: IntervalUnit,
    onSelect: (IntervalUnit) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IntervalUnit.entries.forEach { unit ->
            FilterChip(
                selected = selected == unit,
                onClick = { onSelect(unit) },
                label = { Text(unit.label, maxLines = 1) }
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TargetAppPickerDialog(
    apps: List<InstalledTargetApp>,
    isLoading: Boolean,
    selectedPackage: String?,
    onSelectApp: (TargetApplication) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.target.displayName.lowercase().contains(q) ||
                it.target.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Target Application") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search installed apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.target.packageName }) { item ->
                            val isSelected = item.target.packageName == selectedPackage
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectApp(item.target) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppIconThumbnail(icon = item.icon)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.target.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = item.target.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextSecondary
                                    )
                                    if (!item.isInstalled) {
                                        Text(
                                            text = "Not currently installed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AmberWarning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun AppIconThumbnail(icon: Drawable?) {
    val bitmap = remember(icon) {
        icon?.let { runCatching { it.toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(36.dp)
        )
    } else {
        Icon(
            imageVector = Icons.Outlined.Apps,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(32.dp)
        )
    }
}

private fun buildScheduleSummary(profile: AutomationProfile): String {
    val s = profile.schedule
    val reps = s.maxRepetitions?.let { "$it max" } ?: "Unlimited"
    val submit = if (profile.behavior.pressEnterAfterPaste) "Auto-Enter" else "Paste only"
    val window = if (s.activeWindow.enabled) " · Window ${s.activeWindow.formatWindow()}" else ""
    return "Delay ${s.initialDelayAmount} ${s.initialDelayUnit.label} · Repeat ${s.repeatIntervalAmount} ${s.repeatIntervalUnit.label} · $reps · $submit$window"
}
