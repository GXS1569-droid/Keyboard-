package com.macroflow.app.ui.keyboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.macroflow.app.ui.theme.AmberWarning
import com.macroflow.app.ui.theme.EmeraldNominal
import com.macroflow.app.ui.theme.LocalMacroFlowStyle
import com.macroflow.core.model.KeyboardMacroIcon
import com.macroflow.core.model.KeyboardThemeMode
import com.macroflow.core.model.SystemPermissionSnapshot
import kotlin.math.roundToInt

@Composable
fun KeyboardScreen(
    uiState: KeyboardUiState,
    permissionSnapshot: SystemPermissionSnapshot,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onUpdateScratchpad: (String) -> Unit,
    onSelectCollection: (String) -> Unit,
    onOpenCreateCollection: () -> Unit,
    onOpenRenameCollection: () -> Unit,
    onDeleteActiveCollection: () -> Unit,
    onRestoreDefaults: () -> Unit,
    onCreateMacro: () -> Unit,
    onEditMacro: (com.macroflow.core.model.KeyboardMacroButton) -> Unit,
    onDeleteMacro: (String) -> Unit,
    onMoveMacro: (String, Int) -> Unit,
    onUpdateMacroDraft: ((MacroEditorDraft) -> MacroEditorDraft) -> Unit,
    onSaveMacroDraft: () -> Unit,
    onCancelMacroDraft: () -> Unit,
    onDismissCollectionDialogs: () -> Unit,
    onCreateCollection: (String) -> Unit,
    onRenameCollection: (String) -> Unit,
    onSetHeightPercent: (Int) -> Unit,
    onSetKeySizeScale: (Float) -> Unit,
    onSetKeySpacingDp: (Int) -> Unit,
    onSetKeyCornerRadiusDp: (Int) -> Unit,
    onSetThemeMode: (KeyboardThemeMode) -> Unit,
    onSetShowMacroToolbar: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onSetSoundFeedback: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMacroFlowStyle.current
    val activeCollection = uiState.activeCollection

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(style.cardPadding),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing)
    ) {
        // 1. IME Activation & Privacy Card
        item {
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("MacroFlow Native Keyboard (IME)", style = MaterialTheme.typography.titleLarge)
                    }

                    Text(
                        text = when {
                            permissionSnapshot.isCustomKeyboardSelected -> "Status: Enabled & Active System Keyboard"
                            permissionSnapshot.isCustomKeyboardEnabled -> "Status: Enabled (Tap 'Switch Keyboard' to select it)"
                            else -> "Status: Disabled — Enable MacroFlow Keyboard in Android Settings"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (permissionSnapshot.isCustomKeyboardSelected) EmeraldNominal else AmberWarning
                    )

                    Text(
                        text = "Privacy & Password Safety: MacroFlow Keyboard never logs, uploads, or caches your typing. Password fields trigger private mode automatically, and manual keyboard shortcuts remain strictly separate from timed background automations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenImeSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Enable in Settings")
                        }
                        Button(
                            onClick = onShowImePicker,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Switch Keyboard")
                        }
                    }
                }
            }
        }

        // 2. Test Area + Manual Quick Insert
        item {
            Card(
                shape = RoundedCornerShape(style.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = style.subtleSurfaceColor),
                border = BorderStroke(1.dp, style.borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(style.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Keyboard & Macro Test Pad", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = uiState.scratchpadText,
                        onValueChange = onUpdateScratchpad,
                        label = { Text("Tap here to type with MacroFlow Keyboard") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (activeCollection != null && activeCollection.macros.isNotEmpty()) {
                        Text(
                            text = "Tap a macro chip to preview insertion here:",
                            style = MaterialTheme.typography.bodySmall,
                            color = style.secondaryTextColor
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeCollection.macros.forEach { macro ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val suffix = if (macro.pressEnterAfterInsert) "\n" else ""
                                        onUpdateScratchpad(uiState.scratchpadText + macro.textToInsert + suffix)
                                    },
                                    label = { Text("${macro.icon.glyph} ${macro.label}") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Macro Collections & Macro Buttons Manager
        item {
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
                        Text("Macro Collections", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onRestoreDefaults) {
                            Text("Restore Defaults")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.collections.forEach { col ->
                            FilterChip(
                                selected = col.id == activeCollection?.id,
                                onClick = { onSelectCollection(col.id) },
                                label = { Text("${col.name} (${col.macros.size})") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onOpenCreateCollection, modifier = Modifier.weight(1f)) {
                            Text("New Set")
                        }
                        OutlinedButton(
                            onClick = onOpenRenameCollection,
                            enabled = activeCollection != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Rename")
                        }
                        OutlinedButton(
                            onClick = onDeleteActiveCollection,
                            enabled = uiState.collections.size > 1 && activeCollection != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete Set")
                        }
                    }

                    HorizontalDivider(color = style.borderColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Macros in ${activeCollection?.name ?: "Set"}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Button(onClick = onCreateMacro, enabled = activeCollection != null) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Macro")
                        }
                    }
                }
            }
        }

        if (activeCollection != null) {
            itemsIndexed(activeCollection.macros, key = { _, m -> m.id }) { index, macro ->
                Card(
                    shape = RoundedCornerShape(style.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, style.borderColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${macro.icon.glyph} ${macro.label}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (macro.textToInsert.isEmpty()) "<Enter key only>" else "\"${macro.textToInsert}\"",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = style.secondaryTextColor,
                                maxLines = 2
                            )
                            if (macro.pressEnterAfterInsert) {
                                Text(
                                    text = "Sends Enter after insertion",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { onMoveMacro(macro.id, -1) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move macro up")
                            }
                            IconButton(
                                onClick = { onMoveMacro(macro.id, 1) },
                                enabled = index < activeCollection.macros.lastIndex
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move macro down")
                            }
                            IconButton(onClick = { onEditMacro(macro) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit macro")
                            }
                            IconButton(onClick = { onDeleteMacro(macro.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete macro")
                            }
                        }
                    }
                }
            }
        }

        // 4. Keyboard Appearance & Behavior Customization
        item {
            val s = uiState.settings
            Card(
                shape = RoundedCornerShape(style.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, style.borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(style.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Keyboard Customization", style = MaterialTheme.typography.titleMedium)

                    Text("Keyboard Theme", style = MaterialTheme.typography.bodySmall, color = style.secondaryTextColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = s.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Keyboard Height: ${s.heightPercent}%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = s.heightPercent.toFloat(),
                        onValueChange = { onSetHeightPercent(it.roundToInt()) },
                        valueRange = 75f..130f
                    )

                    Text(
                        text = "Key Font Scale: ${String.format("%.2fx", s.keySizeScale)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = s.keySizeScale,
                        onValueChange = onSetKeySizeScale,
                        valueRange = 0.85f..1.25f
                    )

                    Text("Key Spacing: ${s.keySpacingDp} dp", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = s.keySpacingDp.toFloat(),
                        onValueChange = { onSetKeySpacingDp(it.roundToInt()) },
                        valueRange = 1f..10f
                    )

                    Text("Key Corner Radius: ${s.keyCornerRadiusDp} dp", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = s.keyCornerRadiusDp.toFloat(),
                        onValueChange = { onSetKeyCornerRadiusDp(it.roundToInt()) },
                        valueRange = 2f..18f
                    )

                    KeyboardSwitchRow(
                        label = "Show Macro Toolbar",
                        subtitle = "Display custom macros & profile quick-insert bar above keys",
                        checked = s.showMacroToolbar,
                        onCheckedChange = onSetShowMacroToolbar
                    )
                    KeyboardSwitchRow(
                        label = "Haptic Key Feedback",
                        subtitle = "Vibrate subtly on key and macro taps",
                        checked = s.hapticFeedbackEnabled,
                        onCheckedChange = onSetHapticFeedback
                    )
                    KeyboardSwitchRow(
                        label = "Sound Feedback",
                        subtitle = "Play Android key-click audio feedback when unmuted",
                        checked = s.soundFeedbackEnabled,
                        onCheckedChange = onSetSoundFeedback
                    )
                }
            }
        }
    }

    // Macro Create / Edit Dialog
    uiState.macroEditorDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = onCancelMacroDraft,
            title = { Text(if (draft.existingId == null) "Add Keyboard Macro" else "Edit Keyboard Macro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.label,
                        onValueChange = { v -> onUpdateMacroDraft { it.copy(label = v) } },
                        label = { Text("Button Label (e.g. Continue)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.textToInsert,
                        onValueChange = { v -> onUpdateMacroDraft { it.copy(textToInsert = v) } },
                        label = { Text("Text to Insert (leave blank for Enter-only)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Icon", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardMacroIcon.entries.forEach { icon ->
                            FilterChip(
                                selected = draft.icon == icon,
                                onClick = { onUpdateMacroDraft { it.copy(icon = icon) } },
                                label = { Text("${icon.glyph} ${icon.label}") }
                            )
                        }
                    }
                    KeyboardSwitchRow(
                        label = "Press Enter after insert",
                        subtitle = "Submit immediately after inserting macro text",
                        checked = draft.pressEnterAfterInsert,
                        onCheckedChange = { c -> onUpdateMacroDraft { it.copy(pressEnterAfterInsert = c) } }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onSaveMacroDraft,
                    enabled = draft.label.isNotBlank()
                ) {
                    Text("Save Macro")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMacroDraft) {
                    Text("Cancel")
                }
            }
        )
    }

    if (uiState.showCreateCollectionDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissCollectionDialogs,
            title = { Text("New Macro Collection") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Collection Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { onCreateCollection(nameInput) },
                    enabled = nameInput.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCollectionDialogs) { Text("Cancel") }
            }
        )
    }

    if (uiState.showRenameCollectionDialog && activeCollection != null) {
        var nameInput by remember(activeCollection.id) { mutableStateOf(activeCollection.name) }
        AlertDialog(
            onDismissRequest = onDismissCollectionDialogs,
            title = { Text("Rename Collection") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Collection Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { onRenameCollection(nameInput) },
                    enabled = nameInput.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCollectionDialogs) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun KeyboardSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val style = LocalMacroFlowStyle.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = style.secondaryTextColor)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
