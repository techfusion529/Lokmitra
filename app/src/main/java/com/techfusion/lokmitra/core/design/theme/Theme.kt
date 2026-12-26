package com.techfusion.lokmitra.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LokMitraExtendedColors(
    val cardBorder: Color,
    val verifiedContainer: Color,
    val verifiedContent: Color,
    val pendingContainer: Color,
    val pendingContent: Color,
    val saffronContainer: Color,
    val saffronContent: Color,
    val dangerContainer: Color,
    val dangerContent: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val ambientGlowBlue: Color,
    val ambientGlowPurple: Color
)

private val DarkExtendedColors = LokMitraExtendedColors(
    cardBorder = NavyBorderDark,
    verifiedContainer = Color(0xFF0D3B2A),
    verifiedContent = IndiaGreen400,
    pendingContainer = Color(0xFF3E2D0F),
    pendingContent = PendingAmber400,
    saffronContainer = Color(0xFF43230C),
    saffronContent = UmangSaffron400,
    dangerContainer = Color(0xFF42181E),
    dangerContent = AlertCoral400,
    heroStart = Color(0xFF091636),
    heroMid = Color(0xFF102A63),
    heroEnd = Color(0xFF281C5A),
    ambientGlowBlue = Color(0x4D3B82F6),
    ambientGlowPurple = Color(0x478B5CF6)
)

private val LightExtendedColors = LokMitraExtendedColors(
    cardBorder = LightBorder,
    verifiedContainer = IndiaGreen100,
    verifiedContent = IndiaGreen700,
    pendingContainer = Color(0xFFFEF3C7),
    pendingContent = PendingAmber700,
    saffronContainer = UmangSaffron100,
    saffronContent = UmangSaffron600,
    dangerContainer = Color(0xFFFEE2E2),
    dangerContent = AlertCoral600,
    heroStart = Color(0xFF082252),
    heroMid = Color(0xFF0E3B84),
    heroEnd = Color(0xFF292166),
    ambientGlowBlue = Color(0x443B82F6),
    ambientGlowPurple = Color(0x3B7C3AED)
)

val LocalLokMitraColors = staticCompositionLocalOf { LightExtendedColors }

private val LokMitraDarkColorScheme = darkColorScheme(
    primary = ElectricBlue400,
    onPrimary = Navy950,
    primaryContainer = Navy700,
    onPrimaryContainer = UmangBlue100,
    secondary = UmangSaffron400,
    onSecondary = Navy950,
    secondaryContainer = Color(0xFF43230C),
    onSecondaryContainer = UmangSaffron100,
    tertiary = IndiaGreen400,
    onTertiary = Navy950,
    background = Navy950,
    onBackground = Color(0xFFF1F5F9),
    surface = Navy900,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Navy850,
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = Navy950,
    surfaceContainerLow = Navy900,
    surfaceContainer = Navy850,
    surfaceContainerHigh = Navy800,
    surfaceContainerHighest = Navy700,
    outline = NavyBorderDark,
    outlineVariant = Color(0xFF1D2C50),
    error = AlertCoral400,
    onError = Navy950
)

private val LokMitraLightColorScheme = lightColorScheme(
    primary = UmangBlue700,
    onPrimary = Color.White,
    primaryContainer = UmangBlue100,
    onPrimaryContainer = Color(0xFF072F6B),
    secondary = UmangSaffron600,
    onSecondary = Color.White,
    secondaryContainer = UmangSaffron100,
    onSecondaryContainer = Color(0xFF7C2D12),
    tertiary = IndiaGreen700,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = Slate900,
    surface = LightSurface,
    onSurface = Slate900,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Slate700,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFE),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Slate200,
    outline = LightBorder,
    outlineVariant = Slate200,
    error = AlertCoral600,
    onError = Color.White
)

@Composable
fun LokMitraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LokMitraDarkColorScheme else LokMitraLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalLokMitraColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LokMitraTypography,
            content = content
        )
    }
}
