package com.macroflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MacroFlowDarkColorScheme = darkColorScheme(
    primary = ElectricCobalt,
    onPrimary = ObsidianBackground,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = OnCobaltContainer,
    secondary = EmeraldNominal,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SlateOutline,
    error = CrimsonEmergency,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer
)

@Composable
fun MacroFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MacroFlowDarkColorScheme,
        typography = MacroFlowTypography,
        content = content
    )
}
