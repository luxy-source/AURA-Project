package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// LYVORA Black Liquid Glass Color System
val ObsidianBlack = Color(0xFF050505)      // Primary deep background
val GraphiteDeep = Color(0xFF090909)       // Secondary background / layered scrim
val CarbonSurface = Color(0xFF101010)      // Base dark surface
val GlassElevatedSurface = Color(0xFF161618)
val GlassInteractiveSurface = Color(0xFF1F1F23)

// Preserved semantic aliases for seamless compatibility across screens
val VoidBlack = ObsidianBlack
val DeepObsidian = GraphiteDeep
val DeepCharcoal = CarbonSurface
val ElevatedCharcoal = GlassElevatedSurface
val SlateCharcoal = GlassInteractiveSurface

// Restrained Typography Hierarchy
val TextPrimary = Color(0xFFFFFFFF)        // 100% crisp white
val TextSecondary = Color(0x99FFFFFF)      // 60% translucent white
val TextMuted = Color(0x59FFFFFF)          // 35% translucent white
val TextTertiary = TextMuted

// Translucent Liquid Glass Materials
val GlassFillBase = Color(0xC2111113)      // ~76% smoked obsidian
val GlassFillSubtle = Color(0x8C0C0C0E)    // ~55% subtle surface
val GlassFillElevated = Color(0xDC18181B)  // ~86% floating glass surface
val GlassFillSheet = Color(0xEB101012)     // ~92% modal sheet glass
val GlassFillDialog = Color(0xF2121215)    // ~95% dialog glass

val GlassSpecularTop = Color(0x1EFFFFFF)   // Top inner specular highlight
val GlassBorderTop = Color(0x2BFFFFFF)     // ~17% upper rim reflection
val GlassBorderBottom = Color(0x0DFFFFFF)  // ~5% lower rim falloff
val GlassHairline = Color(0x14FFFFFF)      // ~8% universal separator
val GlassShadow = Color(0xB8000000)

// Minimal Functional Status Tokens (no loud neon or rainbow clutter)
val ElectricPurple = Color(0xFFE5E5EA)     // Compatibility alias -> Liquid Silver
val SoftViolet = Color(0xFFD4D4D8)
val SoftBlue = Color(0xFF7DA2E8)
val SubtleCyan = Color(0xFFF5F5F7)
val EmeraldAurora = Color(0xFF34C759)
val VelvetRose = Color(0xFFE8485C)         // Restrained rose crimson for Favorites / errors
val WarmAmber = Color(0xFFD9A760)
val ErrorCrimson = Color(0xFFFF5A5F)

// Accent Palettes (all deeply restrained against #050505 Black Liquid Glass)
data class AccentPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
)

// Default: Liquid Silver (pure monochrome iOS Liquid Glass aesthetic)
val LiquidSilverPalette = AccentPalette(
    primary = Color(0xFFF5F5F7),
    secondary = Color(0xFFB8B8C0),
    tertiary = Color(0xFFFFFFFF),
    glowPrimary = Color(0xFF26262B),
    glowSecondary = Color(0xFF141417),
)

// Preset 1: Midnight Rose (subtle crimson tint on deep obsidian)
val LiquidVioletPalette = AccentPalette(
    primary = Color(0xFFE8485C),
    secondary = Color(0xFFB85260),
    tertiary = Color(0xFFF2F2F7),
    glowPrimary = Color(0xFF2E1217),
    glowSecondary = Color(0xFF141216),
)

// Preset 2: Slate Blue (muted sapphire glint)
val OceanCyanPalette = AccentPalette(
    primary = Color(0xFF7DA2E8),
    secondary = Color(0xFF9AB6EC),
    tertiary = Color(0xFFF2F2F7),
    glowPrimary = Color(0xFF142034),
    glowSecondary = Color(0xFF101319),
)

// Preset 3: Silver Mist (monochrome liquid glass platinum)
val AuroraGlowPalette = LiquidSilverPalette

// Preset 4: Warm Amber (soft studio brass)
val VelvetRosePalette = AccentPalette(
    primary = Color(0xFFD9A760),
    secondary = Color(0xFFB88D4F),
    tertiary = Color(0xFFF2F2F7),
    glowPrimary = Color(0xFF2C2214),
    glowSecondary = Color(0xFF14120F),
)
