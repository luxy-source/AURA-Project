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

object LyvoraSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val screenHorizontal = 20.dp
    val sectionGap = 28.dp
}

object LyvoraShapes {
    val artworkSmall = RoundedCornerShape(8.dp)
    val artworkMedium = RoundedCornerShape(12.dp)
    val artworkCard = RoundedCornerShape(14.dp)
    val artworkHero = RoundedCornerShape(22.dp)
    val card = RoundedCornerShape(18.dp)
    val cardLarge = RoundedCornerShape(22.dp)
    val miniPlayer = RoundedCornerShape(26.dp)
    val navBar = RoundedCornerShape(28.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dialog = RoundedCornerShape(26.dp)
    val searchField = RoundedCornerShape(24.dp)
}

@Immutable
data class AuraGlassTokens(
    val palette: AccentPalette = LiquidSilverPalette,
    val glassIntensity: Float = 1.0f,
) {
    val surfaceFill: Color
        get() = Color(0xFF111113).copy(alpha = (0.76f * glassIntensity).coerceIn(0.56f, 0.92f))
    val surfaceFillElevated: Color
        get() = Color(0xFF18181B).copy(alpha = (0.86f * glassIntensity).coerceIn(0.66f, 0.95f))
    val surfaceFillSubtle: Color
        get() = Color(0xFF0C0C0E).copy(alpha = (0.58f * glassIntensity).coerceIn(0.40f, 0.80f))
    val sheetFill: Color
        get() = Color(0xFF101012).copy(alpha = (0.93f * glassIntensity).coerceIn(0.84f, 0.98f))
    val borderHighlight: Color
        get() = Color.White.copy(alpha = (0.14f * glassIntensity).coerceIn(0.08f, 0.22f))
    val borderSubtle: Color
        get() = Color.White.copy(alpha = (0.055f * glassIntensity).coerceIn(0.03f, 0.10f))
    val topSpecular: Color
        get() = Color.White.copy(alpha = (0.085f * glassIntensity).coerceIn(0.04f, 0.14f))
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
    themePreset: ThemePreset = ThemePreset.AURORA_GLOW,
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
        onPrimary = if (themePreset == ThemePreset.AURORA_GLOW) ObsidianBlack else Color.White,
        primaryContainer = palette.glowPrimary,
        onPrimaryContainer = TextPrimary,
        secondary = palette.secondary,
        onSecondary = ObsidianBlack,
        secondaryContainer = palette.glowSecondary,
        onSecondaryContainer = TextPrimary,
        tertiary = palette.tertiary,
        onTertiary = ObsidianBlack,
        background = ObsidianBlack,
        onBackground = TextPrimary,
        surface = CarbonSurface,
        onSurface = TextPrimary,
        surfaceVariant = GlassElevatedSurface,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = ObsidianBlack,
        surfaceContainerLow = GraphiteDeep,
        surfaceContainer = CarbonSurface,
        surfaceContainerHigh = GlassElevatedSurface,
        surfaceContainerHighest = GlassInteractiveSurface,
        outline = GlassBorderTop,
        outlineVariant = GlassHairline,
        error = ErrorCrimson,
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
