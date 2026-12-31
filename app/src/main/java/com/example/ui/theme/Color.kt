package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Cohesive SaaS Slate / Zinc + Emerald & Indigo Palette
val GreenPrimary = Color(0xFF10B981)        // Emerald 500
val GreenPrimaryDark = Color(0xFF059669)    // Emerald 600
val GreenPrimaryLight = Color(0xFF34D399)   // Emerald 400
val GreenContainer = Color(0xFFECFDF5)      // Emerald 50
val GreenOnContainer = Color(0xFF064E3B)    // Emerald 900

val IndigoAccent = Color(0xFF4F46E5)        // Indigo 600
val IndigoAccentLight = Color(0xFF818CF8)   // Indigo 400
val IndigoContainer = Color(0xFFEEF2FF)     // Indigo 50

// Light Slate / Zinc Surfaces
val MintSurface = Color(0xFFF8FAFC)         // Slate 50
val PureWhite = Color(0xFFFFFFFF)
val SoftFrostSurface = Color(0xFFF1F5F9)    // Slate 100
val GlassWhiteOverlay = Color(0xD8FFFFFF)
val GlassBorderLight = Color(0x99CBD5E1)    // Slate 300 translucent

val InkPrimary = Color(0xFF0F172A)          // Slate 900
val InkSecondary = Color(0xFF475569)        // Slate 600
val InkMuted = Color(0xFF64748B)            // Slate 500
val OutlineSubtle = Color(0xFFE2E8F0)       // Slate 200

val WarningAmber = Color(0xFFB45309)
val WarningAmberContainer = Color(0xFFFEF3C7)
val DangerRed = Color(0xFFE11D48)           // Rose 600
val DangerRedContainer = Color(0xFFFFF1F2)

// Deep Obsidian Slate / Zinc Dark Surfaces
val DarkBg = Color(0xFF090D16)              // Deep Obsidian
val DarkSurface = Color(0xFF0F172A)         // Slate 900
val DarkSurfaceElevated = Color(0xFF162033) // Layered Slate 850
val DarkOutline = Color(0xFF263349)         // Hairline Glowing Slate
val DarkInkPrimary = Color(0xFFF8FAFC)      // Slate 50
val DarkInkSecondary = Color(0xFF94A3B8)    // Slate 400

// Player Theater Glass Surfaces
val TheaterBlack = Color(0xFF05080F)
val TheaterGlassHud = Color(0xB8090D16)
val TheaterPillFrost = Color(0x88162033)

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
        FirstPlayColorPreset("emerald", "Emerald", Color(0xFF10B981), Color(0xFF059669), Color(0xFFF0FDF4), Color(0xFFECFDF5), Color(0xFF0F1D1B), Color(0xFF34D399)),
        FirstPlayColorPreset("indigo", "Indigo", Color(0xFF4F46E5), Color(0xFF4338CA), Color(0xFFEEF2FF), Color(0xFFE0E7FF), Color(0xFF14182E), Color(0xFF818CF8)),
        FirstPlayColorPreset("mint", "Mint", Color(0xFF14B8A6), Color(0xFF0D9488), Color(0xFFF0FDFA), Color(0xFFCCFBF1), Color(0xFF0E1D1E), Color(0xFF2DD4BF)),
        FirstPlayColorPreset("forest", "Forest", Color(0xFF16A34A), Color(0xFF15803D), Color(0xFFF0FDF4), Color(0xFFDCFCE7), Color(0xFF101E16), Color(0xFF4ADE80)),
        FirstPlayColorPreset("lime", "Lime", Color(0xFF65A30D), Color(0xFF4D7C0F), Color(0xFFF7FEE7), Color(0xFFECFCCB), Color(0xFF181F12), Color(0xFFA3E635)),
        FirstPlayColorPreset("teal", "Teal", Color(0xFF0891B2), Color(0xFF0E7490), Color(0xFFECFEFF), Color(0xFFCFFAFE), Color(0xFF0E1C24), Color(0xFF22D3EE)),
        FirstPlayColorPreset("sky", "Sky Blue", Color(0xFF0284C7), Color(0xFF0369A1), Color(0xFFF0F9FF), Color(0xFFE0F2FE), Color(0xFF0F1B29), Color(0xFF38BDF8)),
        FirstPlayColorPreset("royal", "Royal Blue", Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFFEFF6FF), Color(0xFFDBEAFE), Color(0xFF10192D), Color(0xFF60A5FA)),
        FirstPlayColorPreset("violet", "Violet", Color(0xFF7C3AED), Color(0xFF6D28D9), Color(0xFFF5F3FF), Color(0xFFEDE9FE), Color(0xFF1A142B), Color(0xFFA78BFA)),
        FirstPlayColorPreset("lavender", "Lavender", Color(0xFF9333EA), Color(0xFF7E22CE), Color(0xFFFAF5FF), Color(0xFFF3E8FF), Color(0xFF1E142B), Color(0xFFC084FC)),
        FirstPlayColorPreset("magenta", "Magenta", Color(0xFFC026D3), Color(0xFFA21CAF), Color(0xFFFDF4FF), Color(0xFFFAE8FF), Color(0xFF231428), Color(0xFFE879F9)),
        FirstPlayColorPreset("rose", "Rose", Color(0xFFE11D48), Color(0xFFBE123C), Color(0xFFFFF1F2), Color(0xFFFFE4E6), Color(0xFF26131D), Color(0xFFFB7185)),
        FirstPlayColorPreset("crimson", "Crimson", Color(0xFFDC2626), Color(0xFFB91C1C), Color(0xFFFEF2F2), Color(0xFFFEE2E2), Color(0xFF261315), Color(0xFFF87171)),
        FirstPlayColorPreset("coral", "Coral", Color(0xFFEA580C), Color(0xFFC2410C), Color(0xFFFFF7ED), Color(0xFFFFEDD5), Color(0xFF251712), Color(0xFFFB923C)),
        FirstPlayColorPreset("amber", "Amber", Color(0xFFD97706), Color(0xFFB45309), Color(0xFFFFFBEB), Color(0xFFFEF3C7), Color(0xFF241B10), Color(0xFFFBBF24)),
        FirstPlayColorPreset("gold", "Gold", Color(0xFFCA8A04), Color(0xFFA16207), Color(0xFFFEFCE8), Color(0xFFFEF9C3), Color(0xFF221E10), Color(0xFFFACC15)),
        FirstPlayColorPreset("espresso", "Espresso", Color(0xFF78350F), Color(0xFF451A03), Color(0xFFF5F5F4), Color(0xFFE7E5E4), Color(0xFF1C1917), Color(0xFFD6D3D1)),
        FirstPlayColorPreset("slate", "Slate", Color(0xFF475569), Color(0xFF334155), Color(0xFFF8FAFC), Color(0xFFE2E8F0), Color(0xFF131A26), Color(0xFF94A3B8))
    )

    fun find(key: String): FirstPlayColorPreset {
        return presets.firstOrNull { it.key == key } ?: presets.first()
    }
}
