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
    val cardSurface: Color,
    val subtleSurface: Color,
    val borderSubtle: Color,
    val glassSurface: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val isDark: Boolean
)

val LocalFirstPlayColors = staticCompositionLocalOf {
    FirstPlayExtendedColors(
        headerContainer = GreenContainer,
        headerContent = GreenOnContainer,
        accentPrimary = GreenPrimary,
        accentDark = GreenPrimaryDark,
        cardSurface = PureWhite,
        subtleSurface = SoftFrostSurface,
        borderSubtle = OutlineSubtle,
        glassSurface = GlassWhiteOverlay,
        glassBorderTop = PureWhite,
        glassBorderBottom = GlassBorderLight,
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

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = preset.darkPrimary,
            onPrimary = DarkBg,
            primaryContainer = preset.darkHeaderBg,
            onPrimaryContainer = DarkInkPrimary,
            secondary = preset.darkPrimary,
            onSecondary = DarkBg,
            secondaryContainer = DarkSurfaceElevated,
            onSecondaryContainer = DarkInkPrimary,
            tertiary = preset.primary,
            onTertiary = PureWhite,
            background = DarkBg,
            onBackground = DarkInkPrimary,
            surface = DarkSurface,
            onSurface = DarkInkPrimary,
            surfaceVariant = DarkSurfaceElevated,
            onSurfaceVariant = DarkInkSecondary,
            surfaceContainerLowest = DarkBg,
            surfaceContainerLow = DarkSurface,
            surfaceContainer = DarkSurfaceElevated,
            surfaceContainerHigh = preset.darkHeaderBg,
            outline = DarkOutline,
            outlineVariant = DarkOutline,
            error = Color(0xFFEF5350),
            onError = DarkBg,
            errorContainer = Color(0xFF3E1818),
            onErrorContainer = Color(0xFFFFCDD2)
        )
    } else {
        lightColorScheme(
            primary = preset.primary,
            onPrimary = PureWhite,
            primaryContainer = preset.lightContainer,
            onPrimaryContainer = preset.primaryDark,
            secondary = preset.primary,
            onSecondary = PureWhite,
            secondaryContainer = SoftFrostSurface,
            onSecondaryContainer = InkPrimary,
            tertiary = preset.primaryDark,
            onTertiary = PureWhite,
            background = PureWhite,
            onBackground = InkPrimary,
            surface = PureWhite,
            onSurface = InkPrimary,
            surfaceVariant = MintSurface,
            onSurfaceVariant = InkSecondary,
            surfaceContainerLowest = PureWhite,
            surfaceContainerLow = PureWhite,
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
            headerContainer = preset.darkHeaderBg,
            headerContent = DarkInkPrimary,
            accentPrimary = preset.darkPrimary,
            accentDark = preset.darkPrimary,
            cardSurface = DarkSurface,
            subtleSurface = DarkSurfaceElevated,
            borderSubtle = DarkOutline,
            glassSurface = Color(0xC2131D19),
            glassBorderTop = Color(0x42FFFFFF),
            glassBorderBottom = Color(0x18FFFFFF),
            isDark = true
        )
    } else {
        FirstPlayExtendedColors(
            headerContainer = preset.lightHeaderBg,
            headerContent = preset.primaryDark,
            accentPrimary = preset.primary,
            accentDark = preset.primaryDark,
            cardSurface = PureWhite,
            subtleSurface = SoftFrostSurface,
            borderSubtle = OutlineSubtle,
            glassSurface = Color(0xDCFFFFFF),
            glassBorderTop = Color(0xFFFFFFFF),
            glassBorderBottom = Color(0x70B4CFC0),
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
