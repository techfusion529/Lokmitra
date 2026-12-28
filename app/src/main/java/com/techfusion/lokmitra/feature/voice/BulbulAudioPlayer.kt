package com.techfusion.lokmitra.feature.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Base64
import java.io.File

/**
 * Plays Sarvam Bulbul (`bulbul:v3`) WAV audio responses and supports immediate barge-in stop.
 */
class BulbulAudioPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null

    fun playBase64Wav(
        base64Audio: String,
        onStarted: () -> Unit = {},
        onCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stop()
        val decoded = runCatching { Base64.decode(base64Audio, Base64.DEFAULT) }.getOrNull()
        if (decoded == null || decoded.isEmpty()) {
            onCompleted()
            return
        }

        val outFile = File(context.cacheDir, "bulbul_reply_${System.currentTimeMillis()}.wav")
        runCatching { outFile.writeBytes(decoded) }.onFailure {
            onError("Could not buffer Bulbul audio.")
            return
        }
        tempFile = outFile

        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .build()
            )
            player.setDataSource(outFile.absolutePath)
            player.setOnPreparedListener {
                it.start()
                onStarted()
            }
            player.setOnCompletionListener {
                stop()
                onCompleted()
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
                onCompleted()
                true
            }
            player.prepareAsync()
        }.onFailure {
            stop()
            onError(it.message ?: "Audio playback failed.")
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { tempFile?.delete() }
        tempFile = null
    }
}
