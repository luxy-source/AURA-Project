package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// LYVORA Dark Mode Premium Palette — Deep OLED black & refined charcoal surfaces
val VoidBlack = Color(0xFF000000)
val DeepObsidian = Color(0xFF09090B)
val DeepCharcoal = Color(0xFF111114)
val ElevatedCharcoal = Color(0xFF19191E)
val SlateCharcoal = Color(0xFF23232A)

// Restrained Accent Tokens (keeps existing names for seamless compatibility)
val ElectricPurple = Color(0xFFFA2D48)   // Signature LYVORA Rose Crimson
val SoftViolet = Color(0xFFFF4F67)
val SoftBlue = Color(0xFF5E9BFF)         // Muted Slate Sapphire
val SubtleCyan = Color(0xFFF5F5F7)       // Soft Platinum / Primary Action Accent
val EmeraldAurora = Color(0xFF34C759)    // Clean iOS-style status emerald
val VelvetRose = Color(0xFFFA2D48)       // Favorite / Rose Crimson accent
val WarmAmber = Color(0xFFE5A95C)        // Soft analog amber

// Restrained Translucent Glass Tokens
val GlassWhiteHigh = Color(0x1FFFFFFF)    // ~12% crisp hairline border
val GlassWhiteMedium = Color(0x12FFFFFF)  // ~7% charcoal glass fill
val GlassWhiteLow = Color(0x0AFFFFFF)     // ~4% subtle surface
val GlassWhiteHairline = Color(0x14FFFFFF)
val GlassShadow = Color(0xAA000000)

// Refined Neutral Typography Tokens
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF9C9CA6)
val TextTertiary = Color(0xFF686872)

// Preset Palettes for User Theme Selection
data class AccentPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
)

// Signature LYVORA: Midnight Rose (Apple Music-inspired crimson & deep charcoal)
val LiquidVioletPalette = AccentPalette(
    primary = Color(0xFFFA2D48),
    secondary = Color(0xFFD94A5E),
    tertiary = Color(0xFFFA2D48),
    glowPrimary = Color(0xFF421018),
    glowSecondary = Color(0xFF1A141C),
)

// Slate Blue: Cool restrained sapphire on matte obsidian
val OceanCyanPalette = AccentPalette(
    primary = Color(0xFF5E9BFF),
    secondary = Color(0xFF8AB4F8),
    tertiary = Color(0xFF7CB2FF),
    glowPrimary = Color(0xFF122645),
    glowSecondary = Color(0xFF101929),
)

// Silver Mist: Minimalist monochrome luxury
val AuroraGlowPalette = AccentPalette(
    primary = Color(0xFFE5E5EA),
    secondary = Color(0xFFAEAEB2),
    tertiary = Color(0xFFF5F5F7),
    glowPrimary = Color(0xFF28282E),
    glowSecondary = Color(0xFF161619),
)

// Warm Amber: Analog studio gold & smoked charcoal
val VelvetRosePalette = AccentPalette(
    primary = Color(0xFFE5A95C),
    secondary = Color(0xFFC98B45),
    tertiary = Color(0xFFF0BE7A),
    glowPrimary = Color(0xFF3A2914),
    glowSecondary = Color(0xFF1A1612),
)
