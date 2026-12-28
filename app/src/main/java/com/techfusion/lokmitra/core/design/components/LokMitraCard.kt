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
import com.techfusion.lokmitra.core.design.theme.ElectricBlue400

/**
 * Reusable liquid "glassdrop" surface modifier:
 * - Translucent refractive gradient body
 * - Specular top-left droplet sheen highlight
 * - Subtle bottom-right cyan/violet caustic bounce
 * - Crisp multi-stop Fresnel rim border
 */
fun Modifier.glassdropSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    isDark: Boolean = true,
    tintColor: Color? = null,
    accentRim: Color = ElectricBlue400,
    cornerRadiusDp: Dp = 24.dp,
    borderWidth: Dp = 1.dp
): Modifier {
    val bodyBrush = if (tintColor != null) {
        Brush.linearGradient(
            colors = listOf(
                tintColor.copy(alpha = if (isDark) 0.50f else 0.78f),
                tintColor.copy(alpha = if (isDark) 0.28f else 0.54f)
            )
        )
    } else if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.14f),
                Color(0xFF16274B).copy(alpha = 0.42f),
                Color(0xFF0B1429).copy(alpha = 0.30f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.86f),
                Color(0xFFEAF2FF).copy(alpha = 0.62f),
                Color.White.copy(alpha = 0.72f)
            )
        )
    }

    val rimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.48f),
                accentRim.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.08f),
                Color(0xFFA78BFA).copy(alpha = 0.22f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFF93C5FD).copy(alpha = 0.52f),
                Color(0xFFCBD8EB).copy(alpha = 0.48f),
                Color.White.copy(alpha = 0.85f)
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
                        Color.White.copy(alpha = if (isDark) 0.20f else 0.55f),
                        Color.White.copy(alpha = if (isDark) 0.05f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.18f, size.height * -0.10f),
                    radius = size.maxDimension * 0.68f
                )
            )
            // 2. Subtle bottom-right refractive caustic bounce
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentRim.copy(alpha = if (isDark) 0.12f else 0.10f),
                        Color(0xFFA78BFA).copy(alpha = if (isDark) 0.07f else 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 1.12f),
                    radius = size.maxDimension * 0.62f
                )
            )
            // 3. Draw actual card content above liquid background
            drawContent()
            // 4. Inner glass specular rim arc along the inner edge
            val inset = 1.dp.toPx()
            val cr = (cornerRadiusDp.toPx() - inset).coerceAtLeast(0f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.26f else 0.65f),
                        Color.Transparent,
                        accentRim.copy(alpha = if (isDark) 0.12f else 0.16f)
                    )
                ),
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
        .border(BorderStroke(borderWidth, rimBrush), shape)
}

/**
 * Liquid glassdrop surface card used across LokMitra for a luminous frosted-droplet aesthetic
 * in both Dark and Light themes, with spring press scale feedback when interactive.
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
