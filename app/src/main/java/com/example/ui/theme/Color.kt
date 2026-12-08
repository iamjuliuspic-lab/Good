package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Default Frosted Mint & 3D Leaf-Emerald Palette (harmonized with app logo)
val GreenPrimary = Color(0xFF2EB364)
val GreenPrimaryDark = Color(0xFF1D8849)
val GreenPrimaryLight = Color(0xFF54C56D)
val GreenContainer = Color(0xFFE5FCEB)
val GreenOnContainer = Color(0xFF0A3A1E)

val MintSurface = Color(0xFFF3FDF6)
val PureWhite = Color(0xFFFFFFFF)
val SoftFrostSurface = Color(0xFFEDFEF1)
val GlassWhiteOverlay = Color(0xD8FFFFFF)
val GlassBorderLight = Color(0x70A9DFB9)

val InkPrimary = Color(0xFF0E1B13)
val InkSecondary = Color(0xFF42594B)
val InkMuted = Color(0xFF708779)
val OutlineSubtle = Color(0xFFCDE9D6)

val WarningAmber = Color(0xFFB45309)
val WarningAmberContainer = Color(0xFFFEF3C7)
val DangerRed = Color(0xFFD32F2F)
val DangerRedContainer = Color(0xFFFFEBEE)

// Unified Dark Obsidian & Frosted Emerald Surfaces
val DarkBg = Color(0xFF0A110D)
val DarkSurface = Color(0xFF111C16)
val DarkSurfaceElevated = Color(0xFF192820)
val DarkOutline = Color(0xFF2B4134)
val DarkInkPrimary = Color(0xFFF1F8F3)
val DarkInkSecondary = Color(0xFFA6C0B0)

// Player Theater Glass Surfaces
val TheaterBlack = Color(0xFF060A08)
val TheaterGlassHud = Color(0xB80D1512)
val TheaterPillFrost = Color(0x881A2822)

data class FirstPlayColorPreset(
    val key: String,
    val label: String,
    val primary: Color,
    val primaryDark: Color,
    val lightHeaderBg: Color,
    val lightContainer: Color,
    val darkHeaderBg: Color,
    val darkPrimary: Color
)

object FirstPlayThemeCatalog {
    val presets: List<FirstPlayColorPreset> = listOf(
        FirstPlayColorPreset("emerald", "Emerald", Color(0xFF2EB364), Color(0xFF1D8849), Color(0xFFE5FCEB), Color(0xFFEDFEF1), Color(0xFF13251B), Color(0xFF54C56D)),
        FirstPlayColorPreset("mint", "Mint", Color(0xFF00897B), Color(0xFF00695C), Color(0xFFD8F3EE), Color(0xFFE0F2F1), Color(0xFF152422), Color(0xFF4DB6AC)),
        FirstPlayColorPreset("forest", "Forest", Color(0xFF2E7D32), Color(0xFF1B5E20), Color(0xFFE0F2E1), Color(0xFFE8F5E9), Color(0xFF162417), Color(0xFF66BB6A)),
        FirstPlayColorPreset("lime", "Lime", Color(0xFF689F38), Color(0xFF4B7A23), Color(0xFFEAF5DC), Color(0xFFF1F8E9), Color(0xFF1D2416), Color(0xFFAED581)),
        FirstPlayColorPreset("teal", "Teal", Color(0xFF0097A7), Color(0xFF006978), Color(0xFFD8F3F7), Color(0xFFE0F7FA), Color(0xFF152326), Color(0xFF4DD0E1)),
        FirstPlayColorPreset("sky", "Sky Blue", Color(0xFF0288D1), Color(0xFF01579B), Color(0xFFD9EFFC), Color(0xFFE1F5FE), Color(0xFF15212A), Color(0xFF4FC3F7)),
        FirstPlayColorPreset("royal", "Royal Blue", Color(0xFF1976D2), Color(0xFF0D47A1), Color(0xFFDBEAFE), Color(0xFFE3F2FD), Color(0xFF161F2C), Color(0xFF64B5F6)),
        FirstPlayColorPreset("indigo", "Indigo", Color(0xFF3949AB), Color(0xFF1A237E), Color(0xFFE0E5FA), Color(0xFFE8EAF6), Color(0xFF191C2B), Color(0xFF7986CB)),
        FirstPlayColorPreset("violet", "Violet", Color(0xFF7B1FA2), Color(0xFF4A148C), Color(0xFFF0DDF7), Color(0xFFF3E5F5), Color(0xFF231828), Color(0xFFBA68C8)),
        FirstPlayColorPreset("lavender", "Lavender", Color(0xFF5E35B1), Color(0xFF311B92), Color(0xFFE8E1FA), Color(0xFFEDE7F6), Color(0xFF1E192A), Color(0xFF9575CD)),
        FirstPlayColorPreset("magenta", "Magenta", Color(0xFFC2185B), Color(0xFF880E4F), Color(0xFFFADCE8), Color(0xFFFCE4EC), Color(0xFF29161E), Color(0xFFF06292)),
        FirstPlayColorPreset("rose", "Rose", Color(0xFFE91E63), Color(0xFFAD1457), Color(0xFFFCE0EA), Color(0xFFFCE4EC), Color(0xFF2B171F), Color(0xFFF48FB1)),
        FirstPlayColorPreset("crimson", "Crimson", Color(0xFFD32F2F), Color(0xFF9A0007), Color(0xFFFCE0DF), Color(0xFFFFEBEE), Color(0xFF2A1717), Color(0xFFE57373)),
        FirstPlayColorPreset("coral", "Coral", Color(0xFFE64A19), Color(0xFFBF360C), Color(0xFFFCE5DD), Color(0xFFFBE9E7), Color(0xFF2A1B16), Color(0xFFFF8A65)),
        FirstPlayColorPreset("amber", "Amber", Color(0xFFF57C00), Color(0xFFE65100), Color(0xFFFEEBD6), Color(0xFFFFF3E0), Color(0xFF291F14), Color(0xFFFFB74D)),
        FirstPlayColorPreset("gold", "Gold", Color(0xFFF9A825), Color(0xFFC17900), Color(0xFFFEF4D6), Color(0xFFFFF8E1), Color(0xFF282314), Color(0xFFFFD54F)),
        FirstPlayColorPreset("espresso", "Espresso", Color(0xFF5D4037), Color(0xFF3E2723), Color(0xFFEDE3DF), Color(0xFFEFEBE9), Color(0xFF221B19), Color(0xFFA1887F)),
        FirstPlayColorPreset("slate", "Slate", Color(0xFF455A64), Color(0xFF263238), Color(0xFFE3EAEE), Color(0xFFECEFF1), Color(0xFF1A2024), Color(0xFF90A4AE))
    )

    fun find(key: String): FirstPlayColorPreset {
        return presets.firstOrNull { it.key == key } ?: presets.first()
    }
}
