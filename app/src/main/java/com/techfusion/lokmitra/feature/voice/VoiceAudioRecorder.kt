package com.techfusion.lokmitra.feature.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Telephony-grade 16 kHz mono 16-bit PCM -> WAV recorder using `VOICE_COMMUNICATION`
 * plus hardware AcousticEchoCanceler & NoiseSuppressor so speaker bleed and ambient
 * room noise don't trigger false barge-in interruptions.
 */
class VoiceAudioRecorder {
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val encoding = AudioFormat.ENCODING_PCM_16BIT

    @Volatile
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var recordingThread: Thread? = null
    private val pcmBuffer = ByteArrayOutputStream()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording) return true
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) return false
        val bufferSize = maxOf(minBuf * 2, 4096)

        // Prefer VOICE_COMMUNICATION for hardware DSP echo cancellation + noise suppression
        val record = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, channelConfig, encoding, bufferSize)
        }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            ?: runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, encoding, bufferSize)
            }.getOrNull()
            ?: return false

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        // Enable hardware Acoustic Echo Cancellation & Noise Suppression when available
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            }
        }

        pcmBuffer.reset()
        audioRecord = record
        isRecording = true
        runCatching { record.startRecording() }.onFailure {
            releaseResources()
            return false
        }

        recordingThread = Thread {
            val buf = ByteArray(2048)
            var smoothed = 0f
            while (isRecording) {
                val read = record.read(buf, 0, buf.size)
                if (read > 0) {
                    synchronized(pcmBuffer) {
                        pcmBuffer.write(buf, 0, read)
                    }
                    val raw = computeNormalizedRms(buf, read)
                    // Light smoothing suppresses single-frame clicks / pops
                    smoothed = smoothed * 0.45f + raw * 0.55f
                    _amplitude.value = smoothed
                }
            }
            _amplitude.value = 0f
        }.apply { start() }
        return true
    }

    fun clearBuffer() {
        synchronized(pcmBuffer) { pcmBuffer.reset() }
    }

    fun stopAndBuildWav(): ByteArray {
        isRecording = false
        runCatching { recordingThread?.join(500) }
        recordingThread = null
        releaseResources()
        _amplitude.value = 0f

        val pcm = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        if (pcm.isEmpty()) return ByteArray(0)
        return wrapPcmAsWav(pcm, sampleRate, 1, 16)
    }

    fun cancel() {
        isRecording = false
        runCatching { recordingThread?.join(300) }
        recordingThread = null
        releaseResources()
        synchronized(pcmBuffer) { pcmBuffer.reset() }
        _amplitude.value = 0f
    }

    private fun releaseResources() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }

    private fun computeNormalizedRms(data: ByteArray, length: Int): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val lo = data[i].toInt() and 0xFF
            val hi = data[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sum += sample * sample
            count++
            i += 2
        }
        if (count == 0) return 0f
        val rms = sqrt(sum / count)
        // Noise gate floor so faint room hiss drops to 0
        if (rms < 220.0) return 0f
        return ((rms - 180.0) / 8500.0).toFloat().coerceIn(0f, 1f)
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
        }.array()
        return header + pcm
    }
}
