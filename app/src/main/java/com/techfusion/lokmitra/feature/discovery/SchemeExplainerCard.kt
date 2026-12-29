package com.techfusion.lokmitra.feature.discovery

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.data.remote.dto.SchemeExplainerDto
import com.techfusion.lokmitra.feature.voice.DictateApiEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun formatDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Scheme Audio Explainer player powered by Sarvam Content Studio (dubbed asset or live bulbul:v3 fallback).
 * Lazy-fetches only when the citizen taps Play to save API credits.
 */
@Composable
fun SchemeExplainerCard(
    schemeId: String,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiService = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, DictateApiEntryPoint::class.java).apiService()
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var explainer by remember(schemeId, language.code) { mutableStateOf<SchemeExplainerDto?>(null) }
    var loading by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(1f) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var tempFile by remember { mutableStateOf<File?>(null) }

    fun releasePlayer() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        isPlaying = false
        tempFile?.delete()
        tempFile = null
    }

    DisposableEffect(schemeId, language.code) {
        onDispose { releasePlayer() }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying) {
            val mp = player ?: break
            positionMs = runCatching { mp.currentPosition }.getOrDefault(positionMs)
            durationMs = runCatching { mp.duration }.getOrDefault(durationMs)
            delay(180)
        }
    }

    fun startAudioFromData(dto: SchemeExplainerDto) {
        val b64 = dto.audioBase64
        if (b64.isNullOrBlank()) {
            errorMsg = "Audio brief unavailable right now — read the transcript below."
            return
        }
        scope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    val ext = if (dto.mimeType.contains("mpeg")) "mp3" else "wav"
                    File.createTempFile("lm_explainer_", ".$ext", context.cacheDir).apply {
                        writeBytes(bytes)
                    }
                }
                releasePlayer()
                tempFile = file
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    prepare()
                    if (speed != 1f) {
                        runCatching { playbackParams = PlaybackParams().setSpeed(speed) }
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        positionMs = duration
                    }
                    start()
                }
                durationMs = mp.duration.coerceAtLeast(dto.durationEstimateSeconds * 1000)
                player = mp
                isPlaying = true
            }.onFailure {
                errorMsg = "Could not play audio brief."
                isPlaying = false
            }
        }
    }

    fun onTogglePlay() {
        val existing = player
        if (existing != null) {
            if (isPlaying) {
                runCatching { existing.pause() }
                isPlaying = false
            } else {
                runCatching {
                    existing.playbackParams = PlaybackParams().setSpeed(speed)
                    existing.start()
                }
                isPlaying = true
            }
            return
        }

        val cached = explainer
        if (cached != null) {
            startAudioFromData(cached)
            return
        }

        loading = true
        errorMsg = null
        scope.launch {
            runCatching {
                apiService.getSchemeExplainer(schemeId = schemeId, language = language.code)
            }.onSuccess { res ->
                explainer = res
                loading = false
                startAudioFromData(res)
            }.onFailure {
                loading = false
                errorMsg = "Could not load audio brief."
            }
        }
    }

    val activeCaption = explainer?.captions?.firstOrNull {
        positionMs in it.startMs..it.endMs
    }?.text ?: explainer?.captions?.firstOrNull()?.text ?: explainer?.scriptText

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFEAF1FB).copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD8EB))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.Headphones,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFFFF9933) else Color(0xFFEA580C),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Listen in ${language.nativeName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDark) Color(0xFF0D3B2A) else Color(0xFFDCFCE7)
                ) {
                    Text(
                        text = if (explainer?.provider == "sarvam_content_studio") "Content Studio" else "Content Studio · bulbul:v3",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFDCFCE7) else Color(0xFF14532D),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFFF9933), Color(0xFF138808))))
                        .clickable(enabled = !loading) { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loading -> CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        isPlaying -> Icon(Icons.Outlined.Pause, contentDescription = "Pause", tint = Color.White, modifier = Modifier.size(20.dp))
                        else -> Icon(Icons.Outlined.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Color(0xFFFF9933),
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(positionMs), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (durationMs > 0) formatDuration(durationMs)
                            else explainer?.let { "${it.durationEstimateSeconds}s" } ?: "Audio brief",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = {
                        speed = if (speed == 1f) 1.25f else 1f
                        player?.let { mp ->
                            runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed) }
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = if (speed == 1f) "1×" else "1.25×",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            errorMsg?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }

            if (!activeCaption.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = activeCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
