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

val LocalSyntaxPalette = staticCompositionLocalOf { DarkSyntaxPalette }

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF041C2C),
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = Color(0xFFBDE8FF),
    secondary = MintEmerald,
    onSecondary = Color(0xFF032318),
    secondaryContainer = MintEmeraldContainer,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = VioletPulse,
    onTertiary = Color(0xFF1F1147),
    tertiaryContainer = VioletPulseContainer,
    onTertiaryContainer = Color(0xFFDDD6FE),
    background = ObsidianBackground,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = Color(0xFF090D12),
    surfaceContainerLow = ObsidianBackground,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = ErrorCoral,
    onError = Color(0xFF310B0E),
    errorContainer = ErrorCoralContainer,
    onErrorContainer = Color(0xFFFECACA),
)

private val LightColorScheme = lightColorScheme(
    primary = DaylightCyan,
    onPrimary = Color.White,
    primaryContainer = DaylightCyanContainer,
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = DaylightEmerald,
    onSecondary = Color.White,
    secondaryContainer = DaylightEmeraldContainer,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = DaylightViolet,
    onTertiary = Color.White,
    tertiaryContainer = DaylightVioletContainer,
    onTertiaryContainer = Color(0xFF4C1D95),
    background = DaylightBackground,
    onBackground = DaylightTextPrimary,
    surface = DaylightSurface,
    onSurface = DaylightTextPrimary,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = DaylightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = DaylightBackground,
    surfaceContainer = DaylightSurface,
    surfaceContainerHigh = DaylightSurfaceHigh,
    surfaceContainerHighest = DaylightSurfaceHighest,
    outline = DaylightOutline,
    outlineVariant = DaylightOutlineVariant,
    error = DaylightError,
    onError = Color.White,
    errorContainer = DaylightErrorContainer,
    onErrorContainer = Color(0xFF991B1B),
)

val CodeMateShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun CodeMateTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val syntaxPalette = if (darkTheme) DarkSyntaxPalette else LightSyntaxPalette

    CompositionLocalProvider(LocalSyntaxPalette provides syntaxPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CodeMateTypography,
            shapes = CodeMateShapes,
            content = content,
        )
    }
}

object CodeMateThemeTokens {
    val syntax: SyntaxPalette
        @Composable
        get() = LocalSyntaxPalette.current
}
