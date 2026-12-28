package com.techfusion.lokmitra.feature.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import java.io.File
import java.util.ArrayDeque

enum class AudioOutputRoute {
    SPEAKER,
    EARPIECE
}

private data class QueuedAudioChunk(
    val audioBase64: String,
    val text: String
)

/**
 * Gapless FIFO queue player for streaming Sarvam Bulbul (`bulbul:v3`) WAV chunks with:
 * - Explicit SPEAKER (default) vs EARPIECE routing via AudioManager
 * - Synchronized word-by-word live captions tied to MediaPlayer playback progress
 */
class BulbulAudioPlayer(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val queue = ArrayDeque<QueuedAudioChunk>()
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null
    private var captionRunnable: Runnable? = null

    @Volatile
    private var outputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER

    @Volatile
    private var inCallRouting: Boolean = false

    @Volatile
    private var isPlayingChunk = false

    @Volatile
    private var streamFinished = true

    private var onAllComplete: (() -> Unit)? = null
    private var onPlaybackError: ((String) -> Unit)? = null
    private var onCaptionUpdate: ((String) -> Unit)? = null

    fun setAudioOutputRoute(route: AudioOutputRoute, isCallMode: Boolean = inCallRouting) {
        outputRoute = route
        inCallRouting = isCallMode
        mainHandler.post { applyAudioRoute() }
    }

    fun releaseAudioRouting() {
        inCallRouting = false
        mainHandler.post {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                }
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyAudioRoute() {
        runCatching {
            when (outputRoute) {
                AudioOutputRoute.SPEAKER -> {
                    if (inCallRouting) {
                        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val speaker = audioManager.availableCommunicationDevices
                                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                            if (speaker != null) {
                                audioManager.setCommunicationDevice(speaker)
                            } else {
                                audioManager.clearCommunicationDevice()
                            }
                        } else {
                            audioManager.isSpeakerphoneOn = true
                        }
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            audioManager.clearCommunicationDevice()
                        } else {
                            audioManager.isSpeakerphoneOn = false
                        }
                        audioManager.mode = AudioManager.MODE_NORMAL
                    }
                }
                AudioOutputRoute.EARPIECE -> {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val earpiece = audioManager.availableCommunicationDevices
                            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        if (earpiece != null) {
                            audioManager.setCommunicationDevice(earpiece)
                        }
                    } else {
                        audioManager.isSpeakerphoneOn = false
                    }
                }
            }
        }
    }

    fun playBase64Wav(
        base64Audio: String,
        text: String = "",
        isCallMode: Boolean = false,
        onCaption: (String) -> Unit = {},
        onCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stop()
        inCallRouting = isCallMode
        streamFinished = true
        onCaptionUpdate = onCaption
        onAllComplete = onCompleted
        onPlaybackError = onError
        mainHandler.post { applyAudioRoute() }
        synchronized(queue) { queue.addLast(QueuedAudioChunk(base64Audio, text)) }
        playNextIfIdle()
    }

    fun startStreamingSession(
        isCallMode: Boolean = true,
        onCaption: (String) -> Unit = {},
        onAllCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stop()
        inCallRouting = isCallMode
        streamFinished = false
        onCaptionUpdate = onCaption
        onAllComplete = onAllCompleted
        onPlaybackError = onError
        mainHandler.post { applyAudioRoute() }
    }

    fun enqueueBase64Wav(base64Audio: String, text: String = "") {
        if (base64Audio.isBlank()) return
        synchronized(queue) { queue.addLast(QueuedAudioChunk(base64Audio, text)) }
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

    private fun startCaptionTicker(player: MediaPlayer, chunkText: String) {
        stopCaptionTicker()
        val words = chunkText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return

        val runnable = object : Runnable {
            override fun run() {
                val mp = mediaPlayer ?: return
                if (mp !== player) return
                runCatching {
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val frac = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    val visibleCount = (1 + (frac * words.size).toInt()).coerceIn(1, words.size)
                    // Keep caption concise and readable: sliding window of last 14 words
                    val startIdx = (visibleCount - 14).coerceAtLeast(0)
                    val caption = words.subList(startIdx, visibleCount).joinToString(" ")
                    onCaptionUpdate?.invoke(caption)
                    if (mp.isPlaying) {
                        mainHandler.postDelayed(this, 65L)
                    }
                }
            }
        }
        captionRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopCaptionTicker() {
        captionRunnable?.let { mainHandler.removeCallbacks(it) }
        captionRunnable = null
    }

    private fun playNextIfIdle() {
        val nextChunk: QueuedAudioChunk? = synchronized(queue) {
            if (isPlayingChunk || queue.isEmpty()) null
            else {
                isPlayingChunk = true
                queue.removeFirst()
            }
        }
        if (nextChunk == null) return

        mainHandler.post {
            applyAudioRoute()
            val decoded = runCatching { Base64.decode(nextChunk.audioBase64, Base64.DEFAULT) }.getOrNull()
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
            val usage = if (outputRoute == AudioOutputRoute.SPEAKER) {
                AudioAttributes.USAGE_MEDIA
            } else {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            }
            runCatching {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(usage)
                        .build()
                )
                player.setDataSource(outFile.absolutePath)
                player.setOnPreparedListener { mp ->
                    mp.start()
                    if (nextChunk.text.isNotBlank()) {
                        startCaptionTicker(mp, nextChunk.text)
                    }
                }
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
        stopCaptionTicker()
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
        stopCaptionTicker()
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
        onCaptionUpdate = null
        mainHandler.post { cleanupCurrentPlayer() }
    }
}
