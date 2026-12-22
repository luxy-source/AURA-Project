package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Liquid Glass Palette
val VoidBlack = Color(0xFF08090D)
val DeepCharcoal = Color(0xFF101219)
val ElevatedCharcoal = Color(0xFF161923)
val SlateCharcoal = Color(0xFF1E2230)

// Primary Accents
val ElectricPurple = Color(0xFF8B5CF6)
val SoftViolet = Color(0xFFA78BFA)
val SoftBlue = Color(0xFF60A5FA)
val SubtleCyan = Color(0xFF22D3EE)
val EmeraldAurora = Color(0xFF2DD4BF)
val VelvetRose = Color(0xFFF472B6)
val WarmAmber = Color(0xFFFBBF24)

// Glass Tokens
val GlassWhiteHigh = Color(0x28FFFFFF)    // ~16% border/highlight
val GlassWhiteMedium = Color(0x18FFFFFF)  // ~9.4% card fill
val GlassWhiteLow = Color(0x0DFFFFFF)     // ~5% subtle surface
val GlassWhiteHairline = Color(0x22FFFFFF)
val GlassShadow = Color(0x99000000)

// Text Tokens
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFA6B0C3)
val TextTertiary = Color(0xFF6E778B)

// Preset Palettes for User Theme Selection
data class AccentPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
)

val LiquidVioletPalette = AccentPalette(
    primary = ElectricPurple,
    secondary = SoftBlue,
    tertiary = SubtleCyan,
    glowPrimary = Color(0xFF5B21B6),
    glowSecondary = Color(0xFF1D4ED8),
)

val OceanCyanPalette = AccentPalette(
    primary = SubtleCyan,
    secondary = SoftBlue,
    tertiary = EmeraldAurora,
    glowPrimary = Color(0xFF0E7490),
    glowSecondary = Color(0xFF1E40AF),
)

val AuroraGlowPalette = AccentPalette(
    primary = EmeraldAurora,
    secondary = ElectricPurple,
    tertiary = SoftBlue,
    glowPrimary = Color(0xFF0F766E),
    glowSecondary = Color(0xFF6D28D9),
)

val VelvetRosePalette = AccentPalette(
    primary = VelvetRose,
    secondary = ElectricPurple,
    tertiary = SoftBlue,
    glowPrimary = Color(0xFF9D174D),
    glowSecondary = Color(0xFF4C1D95),
)
