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
        get() = Color.White.copy(alpha = (0.075f * glassIntensity).coerceIn(0.03f, 0.16f))
    val surfaceFillElevated: Color
        get() = Color.White.copy(alpha = (0.115f * glassIntensity).coerceIn(0.05f, 0.22f))
    val surfaceFillSubtle: Color
        get() = Color.White.copy(alpha = (0.045f * glassIntensity).coerceIn(0.02f, 0.10f))
    val borderHighlight: Color
        get() = Color.White.copy(alpha = (0.20f * glassIntensity).coerceIn(0.08f, 0.34f))
    val borderSubtle: Color
        get() = Color.White.copy(alpha = (0.07f * glassIntensity).coerceIn(0.03f, 0.14f))
}

val LocalAuraGlassTokens = staticCompositionLocalOf { AuraGlassTokens() }

val AuraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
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
        onPrimary = VoidBlack,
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
        surfaceContainerLow = DeepCharcoal,
        surfaceContainer = ElevatedCharcoal,
        surfaceContainerHigh = SlateCharcoal,
        surfaceContainerHighest = Color(0xFF252A3A),
        outline = Color.White.copy(alpha = 0.14f),
        outlineVariant = Color.White.copy(alpha = 0.08f),
        error = Color(0xFFFF6B81),
        onError = VoidBlack,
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
