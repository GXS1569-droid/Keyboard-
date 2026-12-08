package com.macroflow.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.macroflow.core.model.AccentColorOption
import com.macroflow.core.model.AppCustomizationSettings
import com.macroflow.core.model.AppThemeMode
import com.macroflow.core.model.InterfaceDensity

@Immutable
data class MacroFlowUiStyle(
    val isDark: Boolean = true,
    val cardCornerRadius: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val sectionSpacing: Dp = 14.dp,
    val animationsEnabled: Boolean = true,
    val surfaceGlassColor: Color = SlateSurface.copy(alpha = 0.86f),
    val subtleSurfaceColor: Color = SlateSurfaceElevated,
    val borderColor: Color = SlateOutline,
    val secondaryTextColor: Color = TextSecondary,
    val mutedTextColor: Color = TextMuted
)

val LocalMacroFlowStyle = staticCompositionLocalOf { MacroFlowUiStyle() }

@Composable
fun MacroFlowTheme(
    settings: AppCustomizationSettings = AppCustomizationSettings(),
    systemAnimationScaleNonZero: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = when (settings.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = Color(settings.accentColor.hexColor)
    val accentContainer = accent.copy(alpha = if (isDark) 0.22f else 0.14f)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = ObsidianBackground,
            primaryContainer = accentContainer,
            onPrimaryContainer = Color(0xFFEFF6FF),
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
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentContainer,
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = Color(0xFF15803D),
            background = Color(0xFFF1F5F9),
            onBackground = Color(0xFF0F172A),
            surface = Color.White,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE2E8F0),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1),
            error = Color(0xFFDC2626),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D)
        )
    }

    val cornerDp = settings.cardCornerRadiusDp.coerceIn(6, 28).dp
    val shapes = Shapes(
        small = RoundedCornerShape((settings.cardCornerRadiusDp - 4).coerceAtLeast(4).dp),
        medium = RoundedCornerShape(cornerDp),
        large = RoundedCornerShape((settings.cardCornerRadiusDp + 4).coerceAtMost(32).dp)
    )

    val effectiveAnimations = settings.animationsEnabled && !settings.reducedMotion && systemAnimationScaleNonZero
    val style = MacroFlowUiStyle(
        isDark = isDark,
        cardCornerRadius = cornerDp,
        cardPadding = settings.interfaceDensity.cardPaddingDp.dp,
        sectionSpacing = settings.interfaceDensity.sectionSpacingDp.dp,
        animationsEnabled = effectiveAnimations,
        surfaceGlassColor = if (isDark) SlateSurface.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.94f),
        subtleSurfaceColor = if (isDark) SlateSurfaceElevated else Color(0xFFF8FAFC),
        borderColor = if (isDark) SlateOutline else Color(0xFFCBD5E1),
        secondaryTextColor = if (isDark) TextSecondary else Color(0xFF475569),
        mutedTextColor = if (isDark) TextMuted else Color(0xFF64748B)
    )

    CompositionLocalProvider(LocalMacroFlowStyle provides style) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MacroFlowTypography,
            shapes = shapes,
            content = content
        )
    }
}
