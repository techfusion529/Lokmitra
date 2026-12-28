package com.techfusion.lokmitra.core.design.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.techfusion.lokmitra.core.design.theme.Navy900
import com.techfusion.lokmitra.core.design.theme.Navy950

private val TricolorSaffron = Color(0xFFFF9933)
private val TricolorGreen = Color(0xFF138808)
private val TricolorGreenGlow = Color(0xFF22C55E)
private val TricolorChakraBlue = Color(0xFF1D4ED8)

/**
 * Deep navy canvas with subtle Indian tricolor ambient radial lighting used on Splash and Voice surfaces.
 */
@Composable
fun AmbientNavyBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Navy950, Navy900, Navy950)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(TricolorSaffron.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.14f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.18f, size.height * 0.14f),
                radius = size.maxDimension * 0.44f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(TricolorChakraBlue.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.42f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.42f),
                radius = size.maxDimension * 0.44f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(TricolorGreenGlow.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(size.width * 0.65f, size.height * 0.86f),
                    radius = size.maxDimension * 0.46f
                ),
                center = Offset(size.width * 0.65f, size.height * 0.86f),
                radius = size.maxDimension * 0.46f
            )
        }
        content()
    }
}

/**
 * Luminous Indian tricolor mesh backdrop so ultra-transparent liquid glassdrop cards
 * glow naturally with saffron, Ashoka blue, and India green depth behind them.
 */
@Composable
fun AmbientGlassCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (isDark) {
                    Brush.verticalGradient(
                        colors = listOf(Navy950, Navy900, Color(0xFF061022))
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFF7ED), Color(0xFFF6FAFF), Color(0xFFF0FDF4))
                    )
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top-left saffron glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(TricolorSaffron.copy(alpha = if (isDark) 0.24f else 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.08f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.08f),
                radius = size.maxDimension * 0.44f
            )
            // Top-right warm Ashoka blue glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(TricolorChakraBlue.copy(alpha = if (isDark) 0.26f else 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.90f, size.height * 0.28f),
                    radius = size.maxDimension * 0.42f
                ),
                center = Offset(size.width * 0.90f, size.height * 0.28f),
                radius = size.maxDimension * 0.42f
            )
            // Mid-left soft white/blue mist
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF38BDF8).copy(alpha = if (isDark) 0.14f else 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.56f),
                    radius = size.maxDimension * 0.36f
                ),
                center = Offset(size.width * 0.14f, size.height * 0.56f),
                radius = size.maxDimension * 0.36f
            )
            // Bottom India green aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isDark) TricolorGreenGlow else TricolorGreen).copy(alpha = if (isDark) 0.22f else 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.80f, size.height * 0.86f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.80f, size.height * 0.86f),
                radius = size.maxDimension * 0.44f
            )
        }
        content()
    }
}
