package com.macroflow.app.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.macroflow.app.ui.theme.LocalMacroFlowStyle
import com.macroflow.core.model.AccentColorOption
import com.macroflow.core.model.AppCustomizationSettings
import com.macroflow.core.model.AppThemeMode
import com.macroflow.core.model.InterfaceDensity
import com.macroflow.core.model.KeyboardCustomizationSettings
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    appSettings: AppCustomizationSettings,
    keyboardSettings: KeyboardCustomizationSettings,
    onUpdateAppSettings: ((AppCustomizationSettings) -> AppCustomizationSettings) -> Unit,
    onUpdateKeyboardSettings: ((KeyboardCustomizationSettings) -> KeyboardCustomizationSettings) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenInputMethodSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalMacroFlowStyle.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(style.cardPadding),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing)
    ) {
        item {
            Text(
                text = "Customization & System Settings",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // Customization Center (Stage 8)
        item {
            Card(
                shape = RoundedCornerShape(style.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, style.borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(style.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Appearance & Customization Center", style = MaterialTheme.typography.titleMedium)

                    Text("App Theme", style = MaterialTheme.typography.bodySmall, color = style.secondaryTextColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = appSettings.themeMode == mode,
                                onClick = { onUpdateAppSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Accent Color", style = MaterialTheme.typography.bodySmall, color = style.secondaryTextColor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentColorOption.entries.forEach { option ->
                            FilterChip(
                                selected = appSettings.accentColor == option,
                                onClick = { onUpdateAppSettings { it.copy(accentColor = option) } },
                                label = { Text(option.label, maxLines = 1) }
                            )
                        }
                    }

                    Text("Interface Density", style = MaterialTheme.typography.bodySmall, color = style.secondaryTextColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InterfaceDensity.entries.forEach { density ->
                            FilterChip(
                                selected = appSettings.interfaceDensity == density,
                                onClick = { onUpdateAppSettings { it.copy(interfaceDensity = density) } },
                                label = { Text(density.label) }
                            )
                        }
                    }

                    Text(
                        text = "Card Corner Radius: ${appSettings.cardCornerRadiusDp} dp",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = appSettings.cardCornerRadiusDp.toFloat(),
                        onValueChange = { value ->
                            onUpdateAppSettings { it.copy(cardCornerRadiusDp = value.roundToInt()) }
                        },
                        valueRange = 6f..28f
                    )

                    Text(
                        text = "Keyboard Height: ${keyboardSettings.heightPercent}% · Spacing: ${keyboardSettings.keySpacingDp} dp",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = keyboardSettings.heightPercent.toFloat(),
                        onValueChange = { v ->
                            onUpdateKeyboardSettings { it.copy(heightPercent = v.roundToInt()) }
                        },
                        valueRange = 75f..130f
                    )

                    SettingsSwitchRow(
                        label = "Interface Animations",
                        subtitle = "Enable smooth state and card transitions",
                        checked = appSettings.animationsEnabled,
                        onCheckedChange = { c -> onUpdateAppSettings { it.copy(animationsEnabled = c) } }
                    )
                    SettingsSwitchRow(
                        label = "Reduced Motion",
                        subtitle = "Minimize motion effects even when animations are enabled",
                        checked = appSettings.reducedMotion,
                        onCheckedChange = { c -> onUpdateAppSettings { it.copy(reducedMotion = c) } }
                    )
                    SettingsSwitchRow(
                        label = "Keyboard Haptic Feedback",
                        subtitle = "Vibrate subtly on keyboard & macro key presses",
                        checked = keyboardSettings.hapticFeedbackEnabled,
                        onCheckedChange = { c -> onUpdateKeyboardSettings { it.copy(hapticFeedbackEnabled = c) } }
                    )
                    SettingsSwitchRow(
                        label = "Keyboard Sound Feedback",
                        subtitle = "Play system key click sound on presses",
                        checked = keyboardSettings.soundFeedbackEnabled,
                        onCheckedChange = { c -> onUpdateKeyboardSettings { it.copy(soundFeedbackEnabled = c) } }
                    )
                }
            }
        }

        // System Permissions & Safety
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
                    Text("System Permissions & Battery Optimization", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Android requires explicit user activation in System Settings for Accessibility automation and Input Method keyboards. Disable aggressive battery restrictions on MacroFlow for reliable multi-minute intervals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                    OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Android Accessibility Settings")
                    }
                    OutlinedButton(onClick = onOpenInputMethodSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Android Keyboard & IME Settings")
                    }
                    OutlinedButton(onClick = onOpenNotificationSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Notification Settings")
                    }
                    OutlinedButton(onClick = onOpenAppDetailsSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open App Info & Battery Settings")
                    }
                }
            }
        }

        // Privacy & Compatibility Notes
        item {
            Card(
                shape = RoundedCornerShape(style.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, style.borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(style.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Privacy & Target App Compatibility", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "• MacroFlow inspects accessibility nodes only within your selected target package and never captures private messages or password fields.\n• Target apps (including ChatGPT Android) update their UI over time; if a composer or Send control cannot be semantically verified, MacroFlow halts safely rather than tapping blind coordinates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryTextColor
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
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
