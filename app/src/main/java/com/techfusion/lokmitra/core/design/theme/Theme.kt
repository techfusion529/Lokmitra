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

private val TricolorSaffron = Color(0xFFFF9933)
private val TricolorSaffronDeep = Color(0xFFEA580C)
private val TricolorGreen = Color(0xFF138808)
private val TricolorGreenBright = Color(0xFF22C55E)
private val TricolorChakraBlue = Color(0xFF1D4ED8)

private val DarkExtendedColors = LokMitraExtendedColors(
    cardBorder = Color(0x55FF9933),
    verifiedContainer = Color(0xFF0D3B2A),
    verifiedContent = TricolorGreenBright,
    pendingContainer = Color(0xFF1E3A5F),
    pendingContent = Color(0xFFFCD34D),
    saffronContainer = Color(0x33FF9933),
    saffronContent = Color(0xFFFFB366),
    dangerContainer = Color(0xFF42181E),
    dangerContent = AlertCoral400,
    heroStart = Color(0xFF091636),
    heroMid = Color(0xFF102A63),
    heroEnd = Color(0xFF0B2E22),
    ambientGlowBlue = Color(0x441D4ED8),
    ambientGlowPurple = Color(0x3D22C55E)
)

private val LightExtendedColors = LokMitraExtendedColors(
    cardBorder = Color(0x55FF9933),
    verifiedContainer = IndiaGreen100,
    verifiedContent = TricolorGreen,
    pendingContainer = Color(0xFFFEF3C7),
    pendingContent = PendingAmber700,
    saffronContainer = UmangSaffron100,
    saffronContent = TricolorSaffronDeep,
    dangerContainer = Color(0xFFFEE2E2),
    dangerContent = AlertCoral600,
    heroStart = Color(0xFF082252),
    heroMid = Color(0xFF0E3B84),
    heroEnd = Color(0xFF0E4A2C),
    ambientGlowBlue = Color(0x331D4ED8),
    ambientGlowPurple = Color(0x33138808)
)

val LocalLokMitraColors = staticCompositionLocalOf { LightExtendedColors }

/** Global Indian Tricolor Material 3 Dark Scheme (Saffron primary · India Green secondary · Ashoka Blue tertiary). */
private val LokMitraDarkColorScheme = darkColorScheme(
    primary = TricolorSaffron,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF163268),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = TricolorGreenBright,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0D3B2A),
    onSecondaryContainer = Color(0xFFDCFCE7),
    tertiary = Color(0xFF60A5FA),
    onTertiary = Color.White,
    background = Navy950,
    onBackground = Color(0xFFF1F5F9),
    surface = Navy900,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF101D38),
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = Navy950,
    surfaceContainerLow = Navy900,
    surfaceContainer = Navy850,
    surfaceContainerHigh = Navy800,
    surfaceContainerHighest = Navy700,
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    error = AlertCoral400,
    onError = Color.White
)

/** Global Indian Tricolor Material 3 Light Scheme (Saffron primary · India Green secondary · Ashoka Blue tertiary). */
private val LokMitraLightColorScheme = lightColorScheme(
    primary = TricolorSaffronDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = TricolorGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCFCE7),
    onSecondaryContainer = Color(0xFF14532D),
    tertiary = TricolorChakraBlue,
    onTertiary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Slate700,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFE),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Slate200,
    outline = Color(0xFFCBD5E1),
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
