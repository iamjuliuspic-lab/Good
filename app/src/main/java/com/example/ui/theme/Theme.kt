package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class FirstPlayExtendedColors(
    val headerContainer: Color,
    val headerContent: Color,
    val accentPrimary: Color,
    val accentDark: Color,
    val accentSecondary: Color,
    val cardSurface: Color,
    val subtleSurface: Color,
    val borderSubtle: Color,
    val glassSurface: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val ambientPrimaryGlow: Color,
    val ambientSecondaryGlow: Color,
    val isDark: Boolean
)

val LocalFirstPlayColors = staticCompositionLocalOf {
    FirstPlayExtendedColors(
        headerContainer = MintSurface,
        headerContent = InkPrimary,
        accentPrimary = GreenPrimary,
        accentDark = GreenPrimaryDark,
        accentSecondary = IndigoAccent,
        cardSurface = PureWhite,
        subtleSurface = SoftFrostSurface,
        borderSubtle = OutlineSubtle,
        glassSurface = GlassWhiteOverlay,
        glassBorderTop = PureWhite,
        glassBorderBottom = GlassBorderLight,
        ambientPrimaryGlow = Color(0x1410B981),
        ambientSecondaryGlow = Color(0x144F46E5),
        isDark = false
    )
}

val FirstPlayShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FirstPlayTheme(
    themeColorKey: String = "emerald",
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val preset = FirstPlayThemeCatalog.find(themeColorKey)
    val secondaryAccent = if (preset.key == "indigo") {
        if (darkTheme) GreenPrimaryLight else GreenPrimary
    } else {
        if (darkTheme) IndigoAccentLight else IndigoAccent
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = preset.darkPrimary,
            onPrimary = DarkBg,
            primaryContainer = preset.darkHeaderBg,
            onPrimaryContainer = DarkInkPrimary,
            secondary = secondaryAccent,
            onSecondary = DarkBg,
            secondaryContainer = DarkSurfaceElevated,
            onSecondaryContainer = DarkInkPrimary,
            tertiary = secondaryAccent,
            onTertiary = DarkBg,
            background = DarkBg,
            onBackground = DarkInkPrimary,
            surface = DarkSurface,
            onSurface = DarkInkPrimary,
            surfaceVariant = DarkSurfaceElevated,
            onSurfaceVariant = DarkInkSecondary,
            surfaceContainerLowest = DarkBg,
            surfaceContainerLow = DarkSurface,
            surfaceContainer = DarkSurfaceElevated,
            surfaceContainerHigh = Color(0xFF1E293B),
            outline = DarkOutline,
            outlineVariant = DarkOutline,
            error = Color(0xFFFB7185),
            onError = DarkBg,
            errorContainer = Color(0xFF3B121F),
            onErrorContainer = Color(0xFFFFE4E6)
        )
    } else {
        lightColorScheme(
            primary = preset.primary,
            onPrimary = PureWhite,
            primaryContainer = preset.lightContainer,
            onPrimaryContainer = preset.primaryDark,
            secondary = secondaryAccent,
            onSecondary = PureWhite,
            secondaryContainer = IndigoContainer,
            onSecondaryContainer = InkPrimary,
            tertiary = secondaryAccent,
            onTertiary = PureWhite,
            background = MintSurface,
            onBackground = InkPrimary,
            surface = PureWhite,
            onSurface = InkPrimary,
            surfaceVariant = SoftFrostSurface,
            onSurfaceVariant = InkSecondary,
            surfaceContainerLowest = PureWhite,
            surfaceContainerLow = MintSurface,
            surfaceContainer = SoftFrostSurface,
            surfaceContainerHigh = preset.lightHeaderBg,
            outline = OutlineSubtle,
            outlineVariant = OutlineSubtle,
            error = DangerRed,
            onError = PureWhite,
            errorContainer = DangerRedContainer,
            onErrorContainer = DangerRed
        )
    }

    val extended = if (darkTheme) {
        FirstPlayExtendedColors(
            headerContainer = Color(0xD90F172A),
            headerContent = DarkInkPrimary,
            accentPrimary = preset.darkPrimary,
            accentDark = preset.darkPrimary,
            accentSecondary = secondaryAccent,
            cardSurface = Color(0xCC0F172A),
            subtleSurface = Color(0xE6162033),
            borderSubtle = DarkOutline,
            glassSurface = Color(0xC911192A),
            glassBorderTop = Color(0x40FFFFFF),
            glassBorderBottom = Color(0x1864748B),
            ambientPrimaryGlow = preset.darkPrimary.copy(alpha = 0.14f),
            ambientSecondaryGlow = secondaryAccent.copy(alpha = 0.14f),
            isDark = true
        )
    } else {
        FirstPlayExtendedColors(
            headerContainer = Color(0xE8F8FAFC),
            headerContent = InkPrimary,
            accentPrimary = preset.primary,
            accentDark = preset.primaryDark,
            accentSecondary = secondaryAccent,
            cardSurface = PureWhite,
            subtleSurface = Color(0xFFF8FAFC),
            borderSubtle = OutlineSubtle,
            glassSurface = Color(0xE6FFFFFF),
            glassBorderTop = Color(0xFFFFFFFF),
            glassBorderBottom = Color(0x99CBD5E1),
            ambientPrimaryGlow = preset.primary.copy(alpha = 0.08f),
            ambientSecondaryGlow = secondaryAccent.copy(alpha = 0.07f),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalFirstPlayColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FirstPlayTypography,
            shapes = FirstPlayShapes,
            content = content
        )
    }
}
