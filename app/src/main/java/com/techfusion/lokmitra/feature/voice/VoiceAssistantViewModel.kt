package com.techfusion.lokmitra.feature.voice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.A2UISurfaceDto
import com.techfusion.lokmitra.data.remote.dto.MinimalVoiceContextDto
import com.techfusion.lokmitra.data.remote.dto.PrismDecisionDto
import com.techfusion.lokmitra.data.remote.dto.VoiceHistoryTurnDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTtsRequestDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTurnRequestDto
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

enum class SaarthiMode { CHAT, CALL }

data class VoiceMessage(
    val id: String,
    val role: String,
    val text: String,
    val languageCode: String = "en-IN",
    val modelTag: String? = null,
    val a2ui: A2UISurfaceDto? = null,
    val audioBase64: String? = null,
    val sourceUtterance: String? = null
)

data class VoiceUiState(
    val saarthiMode: SaarthiMode = SaarthiMode.CHAT,
    val mode: VoiceSessionMode = VoiceSessionMode.IDLE,
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val liveAmplitude: Float = 0f,
    val streamingReply: String = "",
    val streamingA2ui: A2UISurfaceDto? = null,
    val messages: List<VoiceMessage> = emptyList(),
    val playingMessageId: String? = null,
    val lastPrism: PrismDecisionDto? = null,
    val isSending: Boolean = false,
    val isCallActive: Boolean = false,
    val isMuted: Boolean = false,
    val callSeconds: Int = 0,
    val errorMessage: String? = null,
    val statusHint: String = "Tap Start Call to talk naturally with Saarthi"
)

@HiltViewModel
class VoiceAssistantViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apiService: LokMitraApiService,
    private val okHttpClient: OkHttpClient,
    private val apiConfig: ApiConfig,
    private val json: Json,
    private val preferencesRepository: UserPreferencesRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val recorder = VoiceAudioRecorder()
    private val player = BulbulAudioPlayer(context)
    private var turnJob: Job? = null
    private var vadJob: Job? = null
    private var timerJob: Job? = null

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update { it.copy(selectedLanguage = prefs.preferredLanguage) }
            }
        }
        viewModelScope.launch {
            recorder.amplitude.collect { amp ->
                _uiState.update { it.copy(liveAmplitude = amp) }
            }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun setSaarthiMode(next: SaarthiMode) {
        if (_uiState.value.saarthiMode == next) return
        player.stop()
        if (_uiState.value.isCallActive && next == SaarthiMode.CHAT) {
            endLiveCall()
        }
        _uiState.update { it.copy(saarthiMode = next, playingMessageId = null, errorMessage = null) }
    }

    // ---------- Chat Mode ----------
    fun toggleChatMic() {
        if (_uiState.value.mode == VoiceSessionMode.LISTENING) {
            stopChatMicAndSend()
        } else {
            player.stop()
            val ok = recorder.start()
            if (!ok) {
                _uiState.update { it.copy(errorMessage = "Could not open microphone. Please grant mic permission.") }
                return
            }
            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, errorMessage = null) }
        }
    }

    private fun stopChatMicAndSend() {
        _uiState.update { it.copy(mode = VoiceSessionMode.THINKING, isSending = true) }
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            val wav = withContext(Dispatchers.IO) { recorder.stopAndBuildWav() }
            if (wav.size < 1600) {
                _uiState.update { it.copy(mode = VoiceSessionMode.IDLE, isSending = false) }
                return@launch
            }
            runCatching {
                val part = MultipartBody.Part.createFormData("file", "speech.wav", wav.toRequestBody("audio/wav".toMediaType()))
                val stt = apiService.transcribeVoiceAudio(part, null, "transcribe".toRequestBody("text/plain".toMediaType()))
                val txt = stt.transcript.trim()
                if (txt.isEmpty()) {
                    _uiState.update { it.copy(mode = VoiceSessionMode.IDLE, isSending = false, errorMessage = "Didn't catch that — try speaking again.") }
                    return@launch
                }
                val detected = AppLanguage.fromCode(stt.languageCode)
                if (detected != _uiState.value.selectedLanguage) {
                    preferencesRepository.setPreferredLanguage(detected)
                }
                sendUtteranceInternal(txt, stt.languageCode, "chat")
            }.onFailure { e ->
                _uiState.update { it.copy(mode = VoiceSessionMode.IDLE, isSending = false, errorMessage = e.message ?: "Speech recognition failed.") }
            }
        }
    }

    fun sendTextUtterance(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        player.stop()
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            sendUtteranceInternal(text, _uiState.value.selectedLanguage.bcp47Code, "chat")
        }
    }

    fun retryLastTurn() {
        val lastAssistant = _uiState.value.messages.lastOrNull { it.role == "assistant" } ?: return
        val q = lastAssistant.sourceUtterance ?: return
        player.stop()
        turnJob?.cancel()
        _uiState.update { st ->
            st.copy(messages = st.messages.dropLast(1))
        }
        turnJob = viewModelScope.launch {
            sendUtteranceInternal(q, lastAssistant.languageCode, "chat", skipUserBubble = true)
        }
    }

    fun toggleSpeakMessage(msg: VoiceMessage) {
        if (_uiState.value.playingMessageId == msg.id) {
            player.stop()
            _uiState.update { it.copy(playingMessageId = null) }
            return
        }
        if (!msg.audioBase64.isNullOrBlank()) {
            _uiState.update { it.copy(playingMessageId = msg.id) }
            player.playBase64Wav(
                msg.audioBase64,
                onCompleted = { _uiState.update { it.copy(playingMessageId = null) } },
                onError = { _uiState.update { it.copy(playingMessageId = null) } }
            )
            return
        }
        viewModelScope.launch {
            runCatching {
                val res = apiService.synthesizeVoiceTts(
                    VoiceTtsRequestDto(text = msg.text, languageCode = msg.languageCode)
                )
                if (res.audioBase64.isNotBlank()) {
                    _uiState.update { st ->
                        st.copy(
                            playingMessageId = msg.id,
                            messages = st.messages.map { if (it.id == msg.id) it.copy(audioBase64 = res.audioBase64) else it }
                        )
                    }
                    player.playBase64Wav(
                        res.audioBase64,
                        onCompleted = { _uiState.update { it.copy(playingMessageId = null) } },
                        onError = { _uiState.update { it.copy(playingMessageId = null) } }
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(errorMessage = "Voice playback unavailable.") }
            }
        }
    }

    // ---------- Live Call Mode (Continuous Hands-Free VAD + True Barge-In) ----------
    fun startLiveCall() {
        player.stop()
        turnJob?.cancel()
        val ok = recorder.start()
        if (!ok) {
            _uiState.update { it.copy(errorMessage = "Could not open microphone. Please grant mic permission.") }
            return
        }
        _uiState.update {
            it.copy(
                isCallActive = true,
                isMuted = false,
                callSeconds = 0,
                mode = VoiceSessionMode.LISTENING,
                errorMessage = null,
                statusHint = "Listening… speak naturally in any Indian language"
            )
        }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isCallActive) {
                delay(1000)
                _uiState.update { it.copy(callSeconds = it.callSeconds + 1) }
            }
        }
        startVadLoop()
    }

    fun startVadLoop() {
        vadJob?.cancel()
        vadJob = viewModelScope.launch(Dispatchers.Default) {
            var noiseFloor = 0.04f
            var speechStreak = 0
            var heardSpeech = false
            var lastVoiceAt = 0L
            var bargeStartAt = 0L

            while (isActive && _uiState.value.isCallActive) {
                delay(80)
                if (_uiState.value.isMuted) {
                    speechStreak = 0
                    bargeStartAt = 0L
                    continue
                }
                val amp = recorder.amplitude.value
                val now = System.currentTimeMillis()
                val curMode = _uiState.value.mode

                // Track adaptive ambient room noise floor when idle/listening quietly
                if (curMode == VoiceSessionMode.LISTENING && !heardSpeech && amp < 0.22f) {
                    noiseFloor = (noiseFloor * 0.90f + amp * 0.10f).coerceIn(0.02f, 0.16f)
                }

                // STRICT BARGE-IN: ignore speaker bleed, fans & brief clicks; require sustained loud voice
                if (curMode == VoiceSessionMode.SPEAKING) {
                    val bargeThreshold = maxOf(0.55f, noiseFloor * 4.5f)
                    if (amp > bargeThreshold) {
                        if (bargeStartAt == 0L) bargeStartAt = now
                        if (now - bargeStartAt >= 480L) {
                            bargeStartAt = 0L
                            player.stop()
                            turnJob?.cancel()
                            recorder.clearBuffer()
                            heardSpeech = true
                            speechStreak = 2
                            lastVoiceAt = now
                            _uiState.update {
                                it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Go ahead, I’m listening…")
                            }
                        }
                    } else {
                        bargeStartAt = 0L
                    }
                    continue
                }

                if (curMode != VoiceSessionMode.LISTENING) continue

                val speechThreshold = maxOf(0.26f, noiseFloor * 3.0f)
                if (amp > speechThreshold) {
                    speechStreak++
                    if (speechStreak >= 2) {
                        heardSpeech = true
                        lastVoiceAt = now
                    }
                } else {
                    speechStreak = 0
                    if (heardSpeech && (now - lastVoiceAt) > 1200L) {
                        heardSpeech = false
                        val wav = recorder.stopAndBuildWav()
                        if (wav.size > 5600 && _uiState.value.isCallActive) {
                            processLiveCallTurn(wav)
                        } else if (_uiState.value.isCallActive) {
                            recorder.start()
                        }
                    }
                }
            }
        }
    }

    private fun processLiveCallTurn(wav: ByteArray) {
        _uiState.update { it.copy(mode = VoiceSessionMode.THINKING, statusHint = "Understanding with Saaras v4…") }
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            runCatching {
                val part = MultipartBody.Part.createFormData("file", "call.wav", wav.toRequestBody("audio/wav".toMediaType()))
                val stt = apiService.transcribeVoiceAudio(part, null, "transcribe".toRequestBody("text/plain".toMediaType()))
                val txt = stt.transcript.trim()
                if (txt.isEmpty()) {
                    if (_uiState.value.isCallActive) {
                        recorder.start()
                        _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Didn’t catch that — go ahead") }
                    }
                    return@launch
                }
                val detected = AppLanguage.fromCode(stt.languageCode)
                if (detected != _uiState.value.selectedLanguage) {
                    preferencesRepository.setPreferredLanguage(detected)
                }
                sendUtteranceInternal(txt, stt.languageCode, "call")
            }.onFailure {
                if (_uiState.value.isCallActive) {
                    recorder.start()
                    _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening… try again") }
                }
            }
        }
    }

    fun toggleMute() {
        _uiState.update { it.copy(isMuted = !it.isMuted) }
    }

    fun interrupt() {
        player.stop()
        turnJob?.cancel()
        if (_uiState.value.isCallActive) {
            recorder.start()
            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Go ahead, I’m listening…") }
        } else {
            recorder.cancel()
            _uiState.update { it.copy(mode = VoiceSessionMode.IDLE) }
        }
    }

    fun endLiveCall() {
        vadJob?.cancel()
        timerJob?.cancel()
        turnJob?.cancel()
        player.stop()
        recorder.cancel()
        _uiState.update {
            it.copy(
                isCallActive = false,
                isMuted = false,
                mode = VoiceSessionMode.IDLE,
                callSeconds = 0,
                statusHint = "Call ended — tap Start Call anytime"
            )
        }
    }

    // ---------- Shared Turn Runner (SSE + A2UI) ----------
    private suspend fun sendUtteranceInternal(
        utterance: String,
        languageCode: String,
        interactionMode: String,
        skipUserBubble: Boolean = false
    ) {
        if (!skipUserBubble) {
            _uiState.update {
                it.copy(
                    messages = it.messages + VoiceMessage(
                        id = "u_${System.currentTimeMillis()}",
                        role = "user",
                        text = utterance,
                        languageCode = languageCode
                    )
                )
            }
        }
        _uiState.update {
            it.copy(
                mode = VoiceSessionMode.THINKING,
                isSending = interactionMode == "chat",
                streamingReply = "",
                streamingA2ui = null,
                errorMessage = null,
                statusHint = if (interactionMode == "call") "Saarthi is thinking…" else ""
            )
        }

        val profile = profileRepository.observeProfile(_uiState.value.selectedLanguage).firstOrNull()
        val ctx = MinimalVoiceContextDto(
            firstName = profile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() },
            state = profile?.state?.takeIf { it.isNotBlank() },
            district = profile?.district?.takeIf { it.isNotBlank() },
            ageBand = profile?.computedAge?.let { "$it yrs" }
        )
        val history = _uiState.value.messages.takeLast(8).map { VoiceHistoryTurnDto(role = it.role, content = it.text) }
        val reqDto = VoiceTurnRequestDto(
            utterance = utterance,
            languageCode = languageCode,
            includeTtsAudio = interactionMode == "call",
            interactionMode = interactionMode,
            history = history,
            context = ctx
        )

        val ok = streamTurnSse(reqDto, utterance, languageCode, interactionMode)
        if (!ok) fallbackNonStreamingTurn(reqDto, utterance, languageCode, interactionMode)
        _uiState.update { it.copy(isSending = false) }
    }

    private suspend fun streamTurnSse(
        reqDto: VoiceTurnRequestDto,
        utterance: String,
        languageCode: String,
        interactionMode: String
    ): Boolean = withContext(Dispatchers.IO) {
        val baseUrl = apiConfig.baseUrl.trimEnd('/')
        val req = Request.Builder()
            .url("$baseUrl/api/v1/voice/turn/stream")
            .post(json.encodeToString(reqDto).toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")
            .build()

        var fullText = ""
        var a2ui: A2UISurfaceDto? = null
        var audioB64: String? = null
        var streamedAudioChunks = 0
        var gotToken = false

        if (interactionMode == "call" && _uiState.value.isCallActive) {
            player.startStreamingSession(
                onAllCompleted = {
                    if (_uiState.value.isCallActive) {
                        _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening… speak anytime to interrupt") }
                    }
                },
                onError = {
                    if (_uiState.value.isCallActive) {
                        _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
                    }
                }
            )
            // Keep hardware-AEC mic active for barge-in while Saarthi speaks chunks
            recorder.start()
        }

        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val source = resp.body.source()
                var event = ""
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> {
                            val data = line.removePrefix("data:").trim()
                            if (data.isEmpty()) continue
                            when (event) {
                                "prism" -> {
                                    val p = runCatching { json.decodeFromString<PrismDecisionDto>(data) }.getOrNull()
                                    if (p != null) _uiState.update { it.copy(lastPrism = p) }
                                }
                                "a2ui" -> {
                                    a2ui = runCatching { json.decodeFromString<A2UISurfaceDto>(data) }.getOrNull()
                                    if (interactionMode == "chat") _uiState.update { it.copy(streamingA2ui = a2ui) }
                                }
                                "token" -> {
                                    val delta = runCatching {
                                        json.parseToJsonElement(data).jsonObject["delta"]?.jsonPrimitive?.content.orEmpty()
                                    }.getOrDefault("")
                                    if (delta.isNotEmpty()) {
                                        gotToken = true
                                        fullText += delta
                                        _uiState.update {
                                            if (interactionMode == "call") it.copy(statusHint = fullText)
                                            else it.copy(streamingReply = fullText)
                                        }
                                    }
                                }
                                "audio_chunk", "audio" -> {
                                    val chunkB64 = runCatching {
                                        json.parseToJsonElement(data).jsonObject["audio_base64"]?.jsonPrimitive?.content
                                    }.getOrNull()
                                    if (!chunkB64.isNullOrBlank()) {
                                        if (interactionMode == "call" && _uiState.value.isCallActive) {
                                            streamedAudioChunks++
                                            _uiState.update { it.copy(mode = VoiceSessionMode.SPEAKING) }
                                            player.enqueueBase64Wav(chunkB64)
                                        } else {
                                            audioB64 = chunkB64
                                        }
                                    }
                                }
                                "error" -> return@withContext false
                            }
                        }
                    }
                }
            }
        }.onFailure {
            if (interactionMode == "call") player.stop()
            return@withContext false
        }

        if (!gotToken && fullText.isBlank()) {
            if (interactionMode == "call") player.stop()
            return@withContext false
        }
        finishReply(fullText.trim(), utterance, languageCode, interactionMode, a2ui, audioB64, streamedAlready = streamedAudioChunks > 0)
        true
    }

    private suspend fun fallbackNonStreamingTurn(
        reqDto: VoiceTurnRequestDto,
        utterance: String,
        languageCode: String,
        interactionMode: String
    ) {
        runCatching {
            val res = apiService.sendVoiceTurn(reqDto)
            if (res.prism != null) _uiState.update { it.copy(lastPrism = res.prism) }
            finishReply(res.replyText, utterance, languageCode, interactionMode, res.a2ui, res.audioBase64)
        }.onFailure { e ->
            _uiState.update {
                it.copy(
                    mode = if (it.isCallActive) VoiceSessionMode.LISTENING else VoiceSessionMode.IDLE,
                    streamingReply = "",
                    streamingA2ui = null,
                    errorMessage = e.message ?: "Saarthi is temporarily unavailable."
                )
            }
            if (_uiState.value.isCallActive) recorder.start()
        }
    }

    private fun finishReply(
        reply: String,
        sourceUtterance: String,
        languageCode: String,
        interactionMode: String,
        a2ui: A2UISurfaceDto?,
        audioB64: String?,
        streamedAlready: Boolean = false
    ) {
        val msg = VoiceMessage(
            id = "a_${System.currentTimeMillis()}",
            role = "assistant",
            text = reply,
            languageCode = languageCode,
            modelTag = "sarvam-105b-conversations",
            a2ui = a2ui,
            audioBase64 = audioB64,
            sourceUtterance = sourceUtterance
        )
        _uiState.update {
            it.copy(
                messages = it.messages + msg,
                streamingReply = "",
                streamingA2ui = null
            )
        }
        if (interactionMode == "call" && _uiState.value.isCallActive) {
            if (streamedAlready) {
                // Real-time chunks are already playing in BulbulAudioPlayer FIFO queue
                player.markStreamComplete()
            } else if (!audioB64.isNullOrBlank()) {
                _uiState.update { it.copy(mode = VoiceSessionMode.SPEAKING, statusHint = reply) }
                recorder.start()
                player.playBase64Wav(
                    audioB64,
                    onCompleted = {
                        if (_uiState.value.isCallActive) {
                            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening… speak anytime to interrupt") }
                        }
                    },
                    onError = {
                        if (_uiState.value.isCallActive) {
                            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
                        }
                    }
                )
            } else {
                recorder.start()
                _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
            }
        } else {
            _uiState.update { it.copy(mode = VoiceSessionMode.IDLE) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        endLiveCall()
    }
}
