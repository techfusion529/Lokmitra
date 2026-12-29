package com.techfusion.lokmitra.feature.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.techfusion.lokmitra.core.network.LokMitraApiService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DictateApiEntryPoint {
    fun apiService(): LokMitraApiService
}

/**
 * Reusable smart-dictation mic button powered by Sarvam Dictate (`POST /api/v1/voice/dictate`).
 * Captures 16 kHz mono WAV audio, sends LokMitra domain vocabulary hints, and returns clean,
 * punctuated 'finished text' directly into search bars, profile forms, and notes.
 */
@Composable
fun DictateMicButton(
    contextType: String = "search",
    languageCode: String = "auto",
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFFFF9933)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiService = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, DictateApiEntryPoint::class.java).apiService()
    }
    val recorder = remember { VoiceAudioRecorder() }
    var isListening by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (isListening) recorder.stopAndBuildWav()
        }
    }

    fun toggle() {
        if (isProcessing) return
        if (isListening) {
            isListening = false
            isProcessing = true
            val wav = recorder.stopAndBuildWav()
            if (wav.size < 1600) {
                isProcessing = false
                return
            }
            scope.launch {
                runCatching {
                    val filePart = MultipartBody.Part.createFormData(
                        "file",
                        "dictation.wav",
                        wav.toRequestBody("audio/wav".toMediaType())
                    )
                    val langPart = languageCode.toRequestBody("text/plain".toMediaType())
                    val ctxPart = contextType.toRequestBody("text/plain".toMediaType())
                    apiService.dictateVoiceAudio(filePart, langPart, ctxPart, null)
                }.onSuccess { res ->
                    val cleaned = res.text.trim().ifBlank { res.transcript.trim() }
                    if (cleaned.isNotEmpty()) onResult(cleaned)
                }
                isProcessing = false
            }
        } else {
            val ok = recorder.start(saveWavBuffer = true)
            isListening = ok
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) toggle()
    }

    val pulseTransition = rememberInfiniteTransition(label = "dictate_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "dictate_scale"
    )

    Box(modifier = modifier.size(38.dp), contentAlignment = Alignment.Center) {
        if (isListening) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(Color(0xFF22C55E).copy(alpha = 0.28f))
            )
        }
        IconButton(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) toggle() else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            enabled = !isProcessing,
            modifier = Modifier.size(36.dp)
        ) {
            when {
                isProcessing -> CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
                isListening -> Icon(
                    imageVector = Icons.Outlined.Stop,
                    contentDescription = "Stop dictation",
                    tint = Color(0xFF22C55E),
                    modifier = Modifier.size(20.dp)
                )
                else -> Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Dictate with Sarvam Dictate",
                    tint = tint.copy(alpha = 0.92f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
