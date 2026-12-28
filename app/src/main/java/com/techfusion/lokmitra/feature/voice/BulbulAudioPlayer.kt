package com.techfusion.lokmitra.feature.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Base64
import java.io.File
import java.util.ArrayDeque

/**
 * Gapless FIFO queue player for streaming Sarvam Bulbul (`bulbul:v3`) WAV chunks
 * so Saarthi starts speaking the first clause immediately while later chunks arrive.
 */
class BulbulAudioPlayer(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<String>()
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null
    @Volatile
    private var isPlayingChunk = false
    @Volatile
    private var streamFinished = true
    private var onAllComplete: (() -> Unit)? = null
    private var onPlaybackError: ((String) -> Unit)? = null

    fun playBase64Wav(
        base64Audio: String,
        onCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stop()
        streamFinished = true
        onAllComplete = onCompleted
        onPlaybackError = onError
        synchronized(queue) { queue.addLast(base64Audio) }
        playNextIfIdle()
    }

    fun startStreamingSession(
        onAllCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stop()
        streamFinished = false
        onAllComplete = onAllCompleted
        onPlaybackError = onError
    }

    fun enqueueBase64Wav(base64Audio: String) {
        if (base64Audio.isBlank()) return
        synchronized(queue) { queue.addLast(base64Audio) }
        playNextIfIdle()
    }

    fun markStreamComplete() {
        streamFinished = true
        val emptyAndIdle = synchronized(queue) { queue.isEmpty() && !isPlayingChunk }
        if (emptyAndIdle) {
            mainHandler.post {
                val cb = onAllComplete
                onAllComplete = null
                cb?.invoke()
            }
        }
    }

    private fun playNextIfIdle() {
        val nextB64: String? = synchronized(queue) {
            if (isPlayingChunk || queue.isEmpty()) null
            else {
                isPlayingChunk = true
                queue.removeFirst()
            }
        }
        if (nextB64 == null) return

        mainHandler.post {
            val decoded = runCatching { Base64.decode(nextB64, Base64.DEFAULT) }.getOrNull()
            if (decoded == null || decoded.isEmpty()) {
                finishCurrentChunk()
                return@post
            }

            val outFile = File(context.cacheDir, "bulbul_chunk_${System.nanoTime()}.wav")
            runCatching { outFile.writeBytes(decoded) }.onFailure {
                onPlaybackError?.invoke("Could not buffer audio chunk.")
                finishCurrentChunk()
                return@post
            }
            cleanupCurrentPlayer()
            tempFile = outFile

            val player = MediaPlayer()
            mediaPlayer = player
            runCatching {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .build()
                )
                player.setDataSource(outFile.absolutePath)
                player.setOnPreparedListener { it.start() }
                player.setOnCompletionListener { finishCurrentChunk() }
                player.setOnErrorListener { _, _, _ ->
                    finishCurrentChunk()
                    true
                }
                player.prepareAsync()
            }.onFailure {
                onPlaybackError?.invoke(it.message ?: "Audio playback failed.")
                finishCurrentChunk()
            }
        }
    }

    private fun finishCurrentChunk() {
        cleanupCurrentPlayer()
        val hasMore: Boolean
        val shouldNotifyDone: Boolean
        synchronized(queue) {
            isPlayingChunk = false
            hasMore = queue.isNotEmpty()
            shouldNotifyDone = !hasMore && streamFinished
        }
        if (hasMore) {
            playNextIfIdle()
        } else if (shouldNotifyDone) {
            mainHandler.post {
                val cb = onAllComplete
                onAllComplete = null
                cb?.invoke()
            }
        }
    }

    private fun cleanupCurrentPlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { tempFile?.delete() }
        tempFile = null
    }

    fun stop() {
        synchronized(queue) {
            queue.clear()
            isPlayingChunk = false
            streamFinished = true
        }
        onAllComplete = null
        mainHandler.post { cleanupCurrentPlayer() }
    }
}
