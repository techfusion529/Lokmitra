package com.techfusion.lokmitra.feature.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

enum class VoiceSessionMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

/**
 * Gemini Live-inspired multi-ribbon wavy audio animation reactive to real human voice amplitude.
 * Replaces any static center sphere with smooth glowing harmonic waves.
 */
@Composable
fun VoiceWaveVisualizer(
    mode: VoiceSessionMode,
    amplitude: Float,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(150.dp)
) {
    val infinite = rememberInfiniteTransition(label = "voice_wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    VoiceSessionMode.LISTENING -> 1400
                    VoiceSessionMode.SPEAKING -> 1150
                    VoiceSessionMode.THINKING -> 1700
                    VoiceSessionMode.IDLE -> 3200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val targetEnergy = when (mode) {
        VoiceSessionMode.LISTENING -> (0.28f + amplitude * 0.92f).coerceIn(0.28f, 1.0f)
        VoiceSessionMode.SPEAKING -> (0.48f + 0.25f * sin(phase * 2.3f)).coerceIn(0.26f, 0.88f)
        VoiceSessionMode.THINKING -> 0.34f
        VoiceSessionMode.IDLE -> 0.14f
    }
    val smoothEnergy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "wave_energy"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val maxAmp = h * 0.38f * smoothEnergy
        val steps = 80

        val palettes = listOf(
            listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFFB923C)),
            listOf(Color(0xFF60A5FA), Color(0xFFA78BFA), Color(0xFF34D399)),
            listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF60A5FA)),
            listOf(Color(0xFF34D399), Color(0xFF60A5FA), Color(0xFFFB923C))
        )

        val freqs = listOf(1.6f, 2.2f, 2.9f, 1.2f)
        val speedMults = listOf(1f, -1.35f, 1.75f, -0.8f)
        val strokeWidths = listOf(5.5f, 3.8f, 2.8f, 2.2f)
        val alphas = listOf(0.95f, 0.68f, 0.48f, 0.36f)
        val ampScales = listOf(1.0f, 0.78f, 0.56f, 0.64f)

        palettes.forEachIndexed { idx, colors ->
            val path = Path()
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val x = t * w
                // Smooth window envelope so waves taper cleanly to zero at left & right edges
                val envelope = sin(t * PI).toFloat()
                val y = midY + sin(t * freqs[idx] * 2f * PI + phase * speedMults[idx] + idx * 0.7f).toFloat() *
                    maxAmp * ampScales[idx] * envelope * envelope
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            // Subtle outer glow
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(colors.map { it.copy(alpha = alphas[idx] * 0.25f) }),
                style = Stroke(width = strokeWidths[idx] * 3.2f, cap = StrokeCap.Round)
            )
            // Crisp ribbon core
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(colors.map { it.copy(alpha = alphas[idx]) }),
                style = Stroke(width = strokeWidths[idx], cap = StrokeCap.Round)
            )
        }
    }
}
