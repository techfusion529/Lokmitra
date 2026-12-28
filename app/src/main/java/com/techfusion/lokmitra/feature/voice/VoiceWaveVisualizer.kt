package com.techfusion.lokmitra.feature.voice

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class VoiceSessionMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

private val Saffron = Color(0xFFFF9933)
private val AshokaBlue = Color(0xFF1D4ED8)
private val IndiaGreen = Color(0xFF138808)
private val IndiaGreenBright = Color(0xFF22C55E)

/**
 * Calm Indian tricolor bottom-to-top ambient light glow for Saarthi Live Call.
 */
@Composable
fun BottomToTopGlow(
    mode: VoiceSessionMode,
    amplitude: Float,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    val infinite = rememberInfiniteTransition(label = "bottom_glow")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    VoiceSessionMode.SPEAKING -> 950
                    VoiceSessionMode.LISTENING -> 1400
                    VoiceSessionMode.THINKING -> 1650
                    VoiceSessionMode.IDLE -> 2800
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_breath"
    )

    val targetHeight = when (mode) {
        VoiceSessionMode.LISTENING -> (0.34f + amplitude * 0.42f + breath * 0.06f).coerceIn(0.3f, 0.85f)
        VoiceSessionMode.SPEAKING -> (0.48f + breath * 0.24f).coerceIn(0.42f, 0.78f)
        VoiceSessionMode.THINKING -> (0.28f + breath * 0.14f).coerceIn(0.24f, 0.48f)
        VoiceSessionMode.IDLE -> 0.14f + breath * 0.04f
    }
    val smoothHeight by animateFloatAsState(
        targetValue = targetHeight,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 210f),
        label = "glow_height"
    )

    val (leftColor, centerColor, rightColor) = when (mode) {
        VoiceSessionMode.SPEAKING -> Triple(Saffron, Color.White, IndiaGreenBright)
        VoiceSessionMode.LISTENING -> Triple(IndiaGreenBright, AshokaBlue, Saffron)
        VoiceSessionMode.THINKING -> Triple(AshokaBlue, Color.White, IndiaGreen)
        VoiceSessionMode.IDLE -> Triple(Saffron, AshokaBlue, IndiaGreen)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topY = h * (1f - smoothHeight)

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    AshokaBlue.copy(alpha = 0.09f),
                    rightColor.copy(alpha = 0.22f),
                    leftColor.copy(alpha = 0.40f)
                ),
                startY = topY,
                endY = h
            )
        )

        val drift = (breath - 0.5f) * w * 0.14f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(leftColor.copy(alpha = 0.44f), Color.Transparent),
                center = Offset(w * 0.20f + drift, h * 1.02f),
                radius = h * (smoothHeight * 0.78f)
            ),
            radius = h * (smoothHeight * 0.78f),
            center = Offset(w * 0.20f + drift, h * 1.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(centerColor.copy(alpha = 0.26f), Color.Transparent),
                center = Offset(w * 0.50f, h * 1.02f),
                radius = h * (smoothHeight * 0.72f)
            ),
            radius = h * (smoothHeight * 0.72f),
            center = Offset(w * 0.50f, h * 1.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(rightColor.copy(alpha = 0.44f), Color.Transparent),
                center = Offset(w * 0.82f - drift, h * 1.02f),
                radius = h * (smoothHeight * 0.78f)
            ),
            radius = h * (smoothHeight * 0.78f),
            center = Offset(w * 0.82f - drift, h * 1.02f)
        )

        // Luminous Indian tricolor bottom edge bar
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Saffron, Color.White, IndiaGreenBright)
            ),
            topLeft = Offset(0f, h - 6f),
            size = androidx.compose.ui.geometry.Size(w, 6f)
        )
    }
}
