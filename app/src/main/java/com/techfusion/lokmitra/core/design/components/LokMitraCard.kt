package com.techfusion.lokmitra.core.design.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.core.design.theme.ElectricBlue400
import com.techfusion.lokmitra.core.design.theme.Navy850

/**
 * Glassmorphic surface card with crisp translucent frosting, hairline border tuned for both
 * Light and Dark themes, and subtle spring press animation when interactive.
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
    val glassSurface = containerColor ?: if (isDark) {
        Navy850.copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.90f)
    }

    val borderBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                ElectricBlue400.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.08f)
            )
        )
    } else {
        // Subtle cool-slate civic border so light-mode frosted cards never look chalky or double-edged
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFCBD8EB),
                Color(0xFFD8E4F5),
                Color(0xFFC5D5EA)
            )
        )
    }

    val border = BorderStroke(1.dp, borderBrush)
    val shape = RoundedCornerShape(18.dp)
    val colors = CardDefaults.cardColors(containerColor = glassSurface)
    // Zero elevation prevents Material3 ambient shadow from bleeding gray artifacts through translucent fills
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) 0.982f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "glass_card_press_scale"
        )

        Card(
            onClick = onClick,
            modifier = modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation,
            interactionSource = interactionSource
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}
