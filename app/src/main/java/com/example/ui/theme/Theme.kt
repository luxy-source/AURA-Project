package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePreset

@Immutable
data class AuraGlassTokens(
    val palette: AccentPalette = LiquidVioletPalette,
    val glassIntensity: Float = 1.0f,
) {
    val surfaceFill: Color
        get() = Color(0xFF16161A).copy(alpha = (0.82f * glassIntensity).coerceIn(0.62f, 0.94f))
    val surfaceFillElevated: Color
        get() = Color(0xFF1E1E24).copy(alpha = (0.88f * glassIntensity).coerceIn(0.68f, 0.96f))
    val surfaceFillSubtle: Color
        get() = Color(0xFF121216).copy(alpha = (0.72f * glassIntensity).coerceIn(0.50f, 0.88f))
    val borderHighlight: Color
        get() = Color.White.copy(alpha = (0.11f * glassIntensity).coerceIn(0.05f, 0.18f))
    val borderSubtle: Color
        get() = Color.White.copy(alpha = (0.055f * glassIntensity).coerceIn(0.03f, 0.10f))
}

val LocalAuraGlassTokens = staticCompositionLocalOf { AuraGlassTokens() }

val AuraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object AuraTheme {
    val glass: AuraGlassTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalAuraGlassTokens.current
}

@Composable
fun AuraTheme(
    themePreset: ThemePreset = ThemePreset.LIQUID_VIOLET,
    glassIntensity: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val palette = when (themePreset) {
        ThemePreset.LIQUID_VIOLET -> LiquidVioletPalette
        ThemePreset.OCEAN_CYAN -> OceanCyanPalette
        ThemePreset.AURORA_GLOW -> AuroraGlowPalette
        ThemePreset.VELVET_ROSE -> VelvetRosePalette
    }

    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = if (themePreset == ThemePreset.AURORA_GLOW) VoidBlack else Color.White,
        primaryContainer = palette.glowPrimary,
        onPrimaryContainer = TextPrimary,
        secondary = palette.secondary,
        onSecondary = VoidBlack,
        secondaryContainer = palette.glowSecondary,
        onSecondaryContainer = TextPrimary,
        tertiary = palette.tertiary,
        onTertiary = VoidBlack,
        background = VoidBlack,
        onBackground = TextPrimary,
        surface = DeepCharcoal,
        onSurface = TextPrimary,
        surfaceVariant = ElevatedCharcoal,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = VoidBlack,
        surfaceContainerLow = DeepObsidian,
        surfaceContainer = DeepCharcoal,
        surfaceContainerHigh = ElevatedCharcoal,
        surfaceContainerHighest = SlateCharcoal,
        outline = Color.White.copy(alpha = 0.12f),
        outlineVariant = Color.White.copy(alpha = 0.06f),
        error = Color(0xFFFF453A),
        onError = Color.White,
    )

    val glassTokens = AuraGlassTokens(
        palette = palette,
        glassIntensity = glassIntensity,
    )

    CompositionLocalProvider(LocalAuraGlassTokens provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content,
        )
    }
}
