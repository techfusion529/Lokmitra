package com.techfusion.lokmitra.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.core.design.theme.ElectricBlue400
import com.techfusion.lokmitra.core.design.theme.IndiaGreen400
import com.techfusion.lokmitra.core.design.theme.SoftViolet400
import com.techfusion.lokmitra.core.design.theme.UmangBlue600
import com.techfusion.lokmitra.core.design.theme.UmangBlue700
import com.techfusion.lokmitra.core.design.theme.UmangSaffron500

/**
 * Custom LokMitra emblem combining a glowing voice-wave disc with subtle Indian civic
 * saffron-blue-green outer ring accents inspired by UMANG.
 */
@Composable
fun LokMitraLogo(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    animatePulse: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "lokmitra_logo_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val effectiveScale = if (animatePulse) pulseScale else 1f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val minDim = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outerRadius = (minDim / 2f) * 0.92f * effectiveScale

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricBlue400.copy(alpha = 0.30f),
                        SoftViolet400.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius,
                center = center
            )

            // Inner glowing civic blue disc
            val discRadius = minDim * 0.35f
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(UmangBlue700, UmangBlue600, SoftViolet400.copy(alpha = 0.85f)),
                    start = Offset(center.x - discRadius, center.y - discRadius),
                    end = Offset(center.x + discRadius, center.y + discRadius)
                ),
                radius = discRadius,
                center = center
            )

            // Subtle civic tricolor outer ring arcs (saffron top, green bottom)
            val ringRadius = discRadius * 1.16f
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
            val strokeWidth = minDim * 0.032f

            drawArc(
                color = UmangSaffron500.copy(alpha = 0.92f),
                startAngle = -145f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = IndiaGreen400.copy(alpha = 0.92f),
                startAngle = 35f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Voice-pillar equalizer bars inside emblem
            val barWidth = minDim * 0.065f
            val spacing = minDim * 0.055f
            val barHeights = listOf(0.19f, 0.33f, 0.23f)
            val totalWidth = (barWidth * 3) + (spacing * 2)
            val startX = center.x - totalWidth / 2f

            barHeights.forEachIndexed { index, ratio ->
                val barHeight = minDim * ratio
                val left = startX + index * (barWidth + spacing)
                val top = center.y - barHeight / 2f
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}
