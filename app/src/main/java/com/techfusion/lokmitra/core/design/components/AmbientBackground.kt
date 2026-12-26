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
import com.techfusion.lokmitra.core.design.theme.ElectricBlue500
import com.techfusion.lokmitra.core.design.theme.IndiaGreen400
import com.techfusion.lokmitra.core.design.theme.Navy900
import com.techfusion.lokmitra.core.design.theme.Navy950
import com.techfusion.lokmitra.core.design.theme.SoftViolet500
import com.techfusion.lokmitra.core.design.theme.UmangBlue500
import com.techfusion.lokmitra.core.design.theme.UmangSaffron400

/**
 * Deep navy canvas with subtle blue and violet ambient radial lighting used on Splash and Voice surfaces.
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
                    colors = listOf(
                        ElectricBlue500.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.2f, size.height * 0.22f),
                    radius = size.maxDimension * 0.45f
                ),
                center = Offset(size.width * 0.2f, size.height * 0.22f),
                radius = size.maxDimension * 0.45f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SoftViolet500.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.72f),
                    radius = size.maxDimension * 0.48f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.72f),
                radius = size.maxDimension * 0.48f
            )
        }
        content()
    }
}

/**
 * Soft luminous mesh backdrop for Light and Dark themes so frosted glass cards have
 * gentle civic-blue, saffron, and green depth behind them.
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
                        colors = listOf(Navy950, Navy900, Color(0xFF070F24))
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFEEF4FF), Color(0xFFF6F9FF), Color(0xFFF0F6FB))
                    )
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top-left civic blue aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        UmangBlue500.copy(alpha = if (isDark) 0.22f else 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.10f),
                    radius = size.maxDimension * 0.42f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.10f),
                radius = size.maxDimension * 0.42f
            )
            // Top-right warm saffron aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        UmangSaffron400.copy(alpha = if (isDark) 0.14f else 0.13f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.92f, size.height * 0.22f),
                    radius = size.maxDimension * 0.36f
                ),
                center = Offset(size.width * 0.92f, size.height * 0.22f),
                radius = size.maxDimension * 0.36f
            )
            // Mid-left soft violet / indigo glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SoftViolet500.copy(alpha = if (isDark) 0.16f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.18f, size.height * 0.56f),
                    radius = size.maxDimension * 0.40f
                ),
                center = Offset(size.width * 0.18f, size.height * 0.56f),
                radius = size.maxDimension * 0.40f
            )
            // Lower-right subtle India green / teal glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        IndiaGreen400.copy(alpha = if (isDark) 0.12f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.84f),
                    radius = size.maxDimension * 0.38f
                ),
                center = Offset(size.width * 0.84f, size.height * 0.84f),
                radius = size.maxDimension * 0.38f
            )
        }
        content()
    }
}
