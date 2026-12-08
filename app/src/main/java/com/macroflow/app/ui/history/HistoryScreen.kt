package com.macroflow.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.macroflow.app.ui.dashboard.HistoryRowCard
import com.macroflow.app.ui.theme.LocalMacroFlowStyle
import com.macroflow.core.automation.HistoryFilterEngine
import com.macroflow.core.automation.HistoryFilterQuery
import com.macroflow.core.model.AutomationExecution
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.HistoryFilterCategory
import com.macroflow.core.model.HistoryRetentionLimit

@Composable
fun HistoryScreen(
    history: List<AutomationExecution>,
    profiles: List<AutomationProfile>,
    retentionLimit: Int,
    exportStatusMessage: String?,
    onSetRetentionLimit: (Int) -> Unit,
    onExportCsv: (List<AutomationExecution>) -> Unit,
    onExportText: (List<AutomationExecution>) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMacroFlowStyle.current
    var category by remember { mutableStateOf(HistoryFilterCategory.ALL) }
    var searchText by remember { mutableStateOf("") }
    var selectedProfileId by remember { mutableStateOf<String?>(null) }
    var selectedTargetPackage by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val distinctTargets = remember(history) {
        history.map { it.targetPackageName to (it.targetAppName.ifBlank { it.targetPackageName }) }
            .distinctBy { it.first }
    }

    val filtered = remember(history, category, searchText, selectedProfileId, selectedTargetPackage) {
        HistoryFilterEngine.filter(
            entries = history,
            query = HistoryFilterQuery(
                category = category,
                searchText = searchText,
                profileId = selectedProfileId,
                targetPackage = selectedTargetPackage
            )
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(style.cardPadding),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Execution History",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${filtered.size} shown · ${history.size} stored (max $retentionLimit)",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                }
                if (history.isNotEmpty()) {
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("Clear All")
                    }
                }
            }
        }

        if (!exportStatusMessage.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(style.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        text = exportStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Search & Filter Controls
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
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        label = { Text("Search execution ID, profile, app, or error") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HistoryFilterCategory.entries.forEach { itemCategory ->
                            FilterChip(
                                selected = category == itemCategory,
                                onClick = { category = itemCategory },
                                label = { Text(itemCategory.label) }
                            )
                        }
                    }

                    if (profiles.isNotEmpty()) {
                        Text("Filter by Profile", style = MaterialTheme.typography.labelMedium, color = style.secondaryTextColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedProfileId == null,
                                onClick = { selectedProfileId = null },
                                label = { Text("All Profiles") }
                            )
                            profiles.forEach { profile ->
                                FilterChip(
                                    selected = selectedProfileId == profile.id,
                                    onClick = { selectedProfileId = if (selectedProfileId == profile.id) null else profile.id },
                                    label = { Text(profile.name, maxLines = 1) }
                                )
                            }
                        }
                    }

                    if (distinctTargets.isNotEmpty()) {
                        Text("Filter by Target App", style = MaterialTheme.typography.labelMedium, color = style.secondaryTextColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedTargetPackage == null,
                                onClick = { selectedTargetPackage = null },
                                label = { Text("All Apps") }
                            )
                            distinctTargets.forEach { (pkg, name) ->
                                FilterChip(
                                    selected = selectedTargetPackage == pkg,
                                    onClick = { selectedTargetPackage = if (selectedTargetPackage == pkg) null else pkg },
                                    label = { Text(name, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Retention & Export Controls
        item {
            Card(
                shape = RoundedCornerShape(style.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = style.subtleSurfaceColor),
                border = BorderStroke(1.dp, style.borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(style.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Retention & Log Export", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Logs store execution diagnostics only and exclude private message conversations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HistoryRetentionLimit.entries.forEach { limitOption ->
                            FilterChip(
                                selected = retentionLimit == limitOption.maxEntries,
                                onClick = { onSetRetentionLimit(limitOption.maxEntries) },
                                label = { Text(limitOption.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExportCsv(filtered) },
                            enabled = filtered.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Text(" Export CSV")
                        }
                        OutlinedButton(
                            onClick = { onExportText(filtered) },
                            enabled = filtered.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Text(" Export TXT")
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(style.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, style.borderColor)
                ) {
                    Text(
                        text = if (history.isEmpty()) "No execution history recorded yet." else "No history entries match the active filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryTextColor,
                        modifier = Modifier.padding(style.cardPadding)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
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
