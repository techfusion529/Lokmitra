package com.techfusion.lokmitra.core.design.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val GlassSaffron = Color(0xFFFF9933)
private val GlassGreen = Color(0xFF138808)
private val GlassGreenBright = Color(0xFF22C55E)
private val GlassBlue = Color(0xFF3B82F6)

/**
 * Ultra-transparent Indian tricolor liquid "glassdrop" surface modifier:
 * - Very low body opacity so the saffron / blue / green ambient mesh shines through
 * - Specular top-left droplet sheen highlight
 * - Subtle saffron top-left & India green bottom-right refractive caustics
 * - Crisp Indian tricolor rim border (saffron -> white -> India green)
 */
fun Modifier.glassdropSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    isDark: Boolean = true,
    tintColor: Color? = null,
    accentRim: Color = GlassBlue,
    cornerRadiusDp: Dp = 24.dp,
    borderWidth: Dp = 1.dp
): Modifier {
    val bodyBrush = if (tintColor != null) {
        Brush.linearGradient(
            colors = listOf(
                tintColor.copy(alpha = if (isDark) 0.24f else 0.48f),
                tintColor.copy(alpha = if (isDark) 0.12f else 0.30f)
            )
        )
    } else if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                GlassSaffron.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.07f),
                GlassGreenBright.copy(alpha = 0.07f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                GlassSaffron.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.48f),
                GlassGreen.copy(alpha = 0.08f)
            )
        )
    }

    val rimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                GlassSaffron.copy(alpha = 0.52f),
                Color.White.copy(alpha = 0.36f),
                GlassGreenBright.copy(alpha = 0.48f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                GlassSaffron.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.92f),
                GlassGreen.copy(alpha = 0.45f)
            )
        )
    }

    return this
        .clip(shape)
        .background(bodyBrush, shape)
        .drawWithContent {
            // 1. Specular liquid droplet gloss concentrated along the top-left curve
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.18f else 0.48f),
                        GlassSaffron.copy(alpha = if (isDark) 0.06f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.16f, size.height * -0.10f),
                    radius = size.maxDimension * 0.65f
                )
            )
            // 2. Subtle India green bottom-right refractive caustic bounce
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isDark) GlassGreenBright else GlassGreen).copy(alpha = if (isDark) 0.11f else 0.09f),
                        accentRim.copy(alpha = if (isDark) 0.05f else 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 1.12f),
                    radius = size.maxDimension * 0.62f
                )
            )
            drawContent()
            // 3. Delicate inner specular rim highlight
            val inset = 1.dp.toPx()
            val cr = (cornerRadiusDp.toPx() - inset).coerceAtLeast(0f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        GlassSaffron.copy(alpha = if (isDark) 0.22f else 0.28f),
                        Color.White.copy(alpha = if (isDark) 0.26f else 0.55f),
                        GlassGreenBright.copy(alpha = if (isDark) 0.22f else 0.24f)
                    )
                ),
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 0.75.dp.toPx())
            )
        }
        .border(BorderStroke(borderWidth, rimBrush), shape)
}

/**
 * Transparent Indian tricolor liquid glassdrop card used across LokMitra.
 */
@Composable
fun LokMitraCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(24.dp)
    val contentColor = MaterialTheme.colorScheme.onSurface

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) 0.978f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "glassdrop_press_scale"
        )

        Box(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .glassdropSurface(
                    shape = shape,
                    isDark = isDark,
                    tintColor = containerColor,
                    cornerRadiusDp = 24.dp
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(modifier = Modifier.padding(contentPadding), content = content)
            }
        }
    } else {
        Box(
            modifier = modifier.glassdropSurface(
                shape = shape,
                isDark = isDark,
                tintColor = containerColor,
                cornerRadiusDp = 24.dp
            )
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(modifier = Modifier.padding(contentPadding), content = content)
            }
        }
    }
}
