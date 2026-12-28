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

/**
 * Calm, modern bottom-to-top ambient light glow for Saarthi Live Call.
 * Replaces wavy ribbons with luminous vertical radiance rising from the bottom edge.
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

    val (primary, secondary, accent) = when (mode) {
        VoiceSessionMode.SPEAKING -> Triple(
            Color(0xFFFB923C),
            Color(0xFF8B5CF6),
            Color(0xFF3B82F6)
        )
        VoiceSessionMode.LISTENING -> Triple(
            Color(0xFF3B82F6),
            Color(0xFF34D399),
            Color(0xFF8B5CF6)
        )
        VoiceSessionMode.THINKING -> Triple(
            Color(0xFF8B5CF6),
            Color(0xFF60A5FA),
            Color(0xFF3B82F6)
        )
        VoiceSessionMode.IDLE -> Triple(
            Color(0xFF3B82F6),
            Color(0xFF6366F1),
            Color(0xFF1E293B)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topY = h * (1f - smoothHeight)

        // Base full-width vertical bottom-to-top atmospheric wash
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    accent.copy(alpha = 0.09f),
                    secondary.copy(alpha = 0.24f),
                    primary.copy(alpha = 0.46f)
                ),
                startY = topY,
                endY = h
            )
        )

        // Focused rising core light columns for rich depth
        val drift = (breath - 0.5f) * w * 0.14f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.52f), Color.Transparent),
                center = Offset(w * 0.5f + drift, h * 1.02f),
                radius = h * (smoothHeight * 0.92f)
            ),
            radius = h * (smoothHeight * 0.92f),
            center = Offset(w * 0.5f + drift, h * 1.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.36f), Color.Transparent),
                center = Offset(w * 0.22f - drift * 0.5f, h * 1.04f),
                radius = h * (smoothHeight * 0.72f)
            ),
            radius = h * (smoothHeight * 0.72f),
            center = Offset(w * 0.22f - drift * 0.5f, h * 1.04f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.32f), Color.Transparent),
                center = Offset(w * 0.80f - drift * 0.4f, h * 1.04f),
                radius = h * (smoothHeight * 0.68f)
            ),
            radius = h * (smoothHeight * 0.68f),
            center = Offset(w * 0.80f - drift * 0.4f, h * 1.04f)
        )

        // Luminous bottom edge horizon bar
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(secondary.copy(alpha = 0.45f), primary.copy(alpha = 0.95f), accent.copy(alpha = 0.55f))
            ),
            topLeft = Offset(0f, h - 5f),
            size = androidx.compose.ui.geometry.Size(w, 5f)
        )
    }
}
