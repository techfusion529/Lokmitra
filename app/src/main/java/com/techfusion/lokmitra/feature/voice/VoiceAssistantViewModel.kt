package com.techfusion.lokmitra.feature.voice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.A2UISurfaceDto
import com.techfusion.lokmitra.data.remote.dto.ChatSessionSummaryDto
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
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import javax.inject.Inject

enum class SaarthiMode { CHAT, CALL }

data class CallEndedSummary(
    val durationSeconds: Int,
    val turns: Int
)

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
    val audioOutputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val liveAmplitude: Float = 0f,
    val streamingReply: String = "",
    val streamingA2ui: A2UISurfaceDto? = null,
    val messages: List<VoiceMessage> = emptyList(),
    val playingMessageId: String? = null,
    val lastPrism: PrismDecisionDto? = null,
    val isSending: Boolean = false,
    val isCallActive: Boolean = false,
    val isMuted: Boolean = false,
    val isSttStreamingConnected: Boolean = false,
    val callSeconds: Int = 0,
    val callTurns: Int = 0,
    val callEndedSummary: CallEndedSummary? = null,
    val liveUserCaption: String = "",
    val liveAssistantCaption: String = "",
    val activeSessionId: String? = null,
    val sessions: List<ChatSessionSummaryDto> = emptyList(),
    val isLoadingSessions: Boolean = false,
    val firstName: String = "",
    val errorMessage: String? = null,
    val statusHint: String = "Speak naturally in any Indian language"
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
    private var timerJob: Job? = null
    private var sttWebSocket: WebSocket? = null
    private var activeSttLang: String = "auto"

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
        player.setAudioOutputRoute(AudioOutputRoute.SPEAKER, isCallMode = false)
        viewModelScope.launch {
            runCatching {
                val lang = preferencesRepository.preferences.firstOrNull()?.preferredLanguage ?: AppLanguage.ENGLISH
                val profile = profileRepository.observeProfile(lang).firstOrNull()
                val rawFirst = profile?.displayName?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty()
                val cleanFirst = rawFirst.lowercase().replaceFirstChar { it.uppercase() }
                if (cleanFirst.isNotBlank()) {
                    _uiState.update { it.copy(firstName = cleanFirst) }
                }
            }
        }
        loadSessions()
    }

    fun loadSessions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSessions = true) }
            runCatching { apiService.listChatSessions().sessions }
                .onSuccess { list -> _uiState.update { it.copy(sessions = list, isLoadingSessions = false) } }
                .onFailure { _uiState.update { it.copy(isLoadingSessions = false) } }
        }
    }

    fun openSession(sessionId: String) {
        viewModelScope.launch {
            runCatching { apiService.getChatSession(sessionId) }
                .onSuccess { detail ->
                    val msgs = detail.messages.map { m ->
                        VoiceMessage(
                            id = m.id,
                            role = m.role,
                            text = m.text,
                            languageCode = m.languageCode,
                            modelTag = m.modelTag,
                            a2ui = m.a2ui
                        )
                    }
                    _uiState.update {
                        it.copy(
                            activeSessionId = detail.id,
                            messages = msgs,
                            streamingReply = "",
                            streamingA2ui = null,
                            saarthiMode = SaarthiMode.CHAT,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(errorMessage = e.message ?: "Could not load conversation.") }
                }
        }
    }

    fun startNewSession() {
        player.stop()
        turnJob?.cancel()
        _uiState.update {
            it.copy(
                activeSessionId = null,
                messages = emptyList(),
                streamingReply = "",
                streamingA2ui = null,
                lastPrism = null,
                errorMessage = null
            )
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            runCatching { apiService.deleteChatSession(sessionId) }
                .onSuccess {
                    _uiState.update { st ->
                        st.copy(
                            sessions = st.sessions.filterNot { it.id == sessionId },
                            activeSessionId = if (st.activeSessionId == sessionId) null else st.activeSessionId,
                            messages = if (st.activeSessionId == sessionId) emptyList() else st.messages
                        )
                    }
                }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun toggleAudioOutputRoute() {
        val next = if (_uiState.value.audioOutputRoute == AudioOutputRoute.SPEAKER) {
            AudioOutputRoute.EARPIECE
        } else {
            AudioOutputRoute.SPEAKER
        }
        player.setAudioOutputRoute(next, isCallMode = _uiState.value.isCallActive)
        _uiState.update { it.copy(audioOutputRoute = next) }
    }

    fun setSaarthiMode(next: SaarthiMode) {
        if (_uiState.value.saarthiMode == next) return
        player.stop()
        if (_uiState.value.isCallActive && next == SaarthiMode.CHAT) {
            endLiveCall()
        }
        _uiState.update {
            it.copy(
                saarthiMode = next,
                playingMessageId = null,
                errorMessage = null,
                callEndedSummary = if (next == SaarthiMode.CHAT) null else it.callEndedSummary
            )
        }
    }

    fun dismissCallEndedSummary() {
        _uiState.update { it.copy(callEndedSummary = null) }
    }

    // ---------- Chat Mode ----------
    fun toggleChatMic() {
        if (_uiState.value.mode == VoiceSessionMode.LISTENING) {
            stopChatMicAndSend()
        } else {
            player.stop()
            recorder.onPcmFrame = null
            val ok = recorder.start(saveWavBuffer = true)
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
                val dictated = apiService.dictateVoiceAudio(
                    part,
                    "auto".toRequestBody("text/plain".toMediaType()),
                    "chat".toRequestBody("text/plain".toMediaType()),
                    null
                )
                val txt = dictated.text.trim().ifBlank { dictated.transcript.trim() }
                if (txt.isEmpty()) {
                    _uiState.update { it.copy(mode = VoiceSessionMode.IDLE, isSending = false, errorMessage = "Didn't catch that — try speaking again.") }
                    return@launch
                }
                val detected = AppLanguage.fromCode(dictated.languageCode)
                if (detected != _uiState.value.selectedLanguage) {
                    preferencesRepository.setPreferredLanguage(detected)
                }
                sendUtteranceInternal(txt, dictated.languageCode, "chat")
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
        _uiState.update { st -> st.copy(messages = st.messages.dropLast(1)) }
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
        player.setAudioOutputRoute(_uiState.value.audioOutputRoute, isCallMode = false)
        if (!msg.audioBase64.isNullOrBlank()) {
            _uiState.update { it.copy(playingMessageId = msg.id) }
            player.playBase64Wav(
                msg.audioBase64,
                text = msg.text,
                isCallMode = false,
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
                        text = msg.text,
                        isCallMode = false,
                        onCompleted = { _uiState.update { it.copy(playingMessageId = null) } },
                        onError = { _uiState.update { it.copy(playingMessageId = null) } }
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(errorMessage = "Voice playback unavailable.") }
            }
        }
    }

    // ---------- Live Call Mode (True Realtime Streaming STT WS + Synced TTS Word Captions) ----------
    fun startLiveCall() {
        player.stop()
        turnJob?.cancel()
        closeSttWebSocket()

        recorder.muted = false
        player.setAudioOutputRoute(_uiState.value.audioOutputRoute, isCallMode = true)

        val ok = recorder.start(saveWavBuffer = false)
        if (!ok) {
            _uiState.update { it.copy(errorMessage = "Could not open microphone. Please grant mic permission.") }
            return
        }

        _uiState.update {
            it.copy(
                isCallActive = true,
                isMuted = false,
                callSeconds = 0,
                callTurns = 0,
                callEndedSummary = null,
                liveUserCaption = "",
                liveAssistantCaption = "",
                mode = VoiceSessionMode.LISTENING,
                errorMessage = null,
                statusHint = "Listening… speak naturally"
            )
        }

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isCallActive) {
                delay(1000)
                _uiState.update { it.copy(callSeconds = it.callSeconds + 1) }
            }
        }

        connectRealtimeSttWebSocket()
    }

    private fun connectRealtimeSttWebSocket() {
        closeSttWebSocket()
        val httpBase = apiConfig.baseUrl.trimEnd('/')
        val wsBase = when {
            httpBase.startsWith("https://") -> "wss://" + httpBase.removePrefix("https://")
            httpBase.startsWith("http://") -> "ws://" + httpBase.removePrefix("http://")
            else -> "wss://$httpBase"
        }
        val wsUrl = "$wsBase/api/v1/voice/stt/ws?language_code=auto"
        val req = Request.Builder().url(wsUrl).build()

        sttWebSocket = okHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _uiState.update {
                    it.copy(
                        isSttStreamingConnected = true,
                        statusHint = "Listening…"
                    )
                }
                recorder.onPcmFrame = { pcm ->
                    if (_uiState.value.isCallActive && !_uiState.value.isMuted) {
                        webSocket.send(pcm.toByteString())
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!_uiState.value.isCallActive) return
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val ev = obj["event"]?.jsonPrimitive?.content.orEmpty()

                when (ev) {
                    "vad.speech_start" -> {
                        if (_uiState.value.mode == VoiceSessionMode.LISTENING) {
                            _uiState.update { it.copy(statusHint = "Listening…") }
                        }
                    }
                    "transcript.partial" -> {
                        val partial = obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                        if (partial.isEmpty()) return

                        // Smart barge-in: only interrupt Saarthi if Sarvam actually transcribes real spoken words!
                        if (_uiState.value.mode == VoiceSessionMode.SPEAKING) {
                            val wordCount = partial.split(Regex("\\s+")).count { it.isNotBlank() }
                            if (wordCount >= 2) {
                                player.stop()
                                turnJob?.cancel()
                                _uiState.update {
                                    it.copy(
                                        mode = VoiceSessionMode.LISTENING,
                                        liveAssistantCaption = "",
                                        liveUserCaption = partial,
                                        statusHint = "Listening…"
                                    )
                                }
                            }
                            return
                        }

                        _uiState.update {
                            it.copy(
                                liveUserCaption = partial,
                                statusHint = ""
                            )
                        }
                    }
                    "transcript.final" -> {
                        val finalTxt = obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                        val langCode = obj["language_code"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                            ?: activeSttLang.takeIf { it != "auto" }
                            ?: _uiState.value.selectedLanguage.bcp47Code
                        if (finalTxt.isNotEmpty() && _uiState.value.isCallActive) {
                            activeSttLang = langCode
                            val detected = AppLanguage.fromCode(langCode)
                            if (detected != _uiState.value.selectedLanguage) {
                                viewModelScope.launch { preferencesRepository.setPreferredLanguage(detected) }
                            }
                            _uiState.update {
                                it.copy(
                                    liveUserCaption = finalTxt,
                                    liveAssistantCaption = "",
                                    callTurns = it.callTurns + 1,
                                    mode = VoiceSessionMode.THINKING,
                                    statusHint = "Thinking…"
                                )
                            }
                            turnJob?.cancel()
                            turnJob = viewModelScope.launch {
                                sendUtteranceInternal(finalTxt, langCode, "call")
                            }
                        }
                    }
                    "error" -> {
                        val msg = obj["message"]?.jsonPrimitive?.content ?: "Voice stream interrupted."
                        _uiState.update { it.copy(errorMessage = msg) }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _uiState.update { it.copy(isSttStreamingConnected = false) }
                // Auto-reconnect once while call stays active
                if (_uiState.value.isCallActive) {
                    viewModelScope.launch {
                        delay(1200)
                        if (_uiState.value.isCallActive && sttWebSocket === webSocket) {
                            connectRealtimeSttWebSocket()
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _uiState.update { it.copy(isSttStreamingConnected = false) }
            }
        })
    }

    private fun closeSttWebSocket() {
        recorder.onPcmFrame = null
        runCatching { sttWebSocket?.close(1000, "Call ended") }
        sttWebSocket = null
        _uiState.update { it.copy(isSttStreamingConnected = false) }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        recorder.muted = next
        _uiState.update {
            it.copy(
                isMuted = next,
                statusHint = if (next) "Microphone muted" else if (it.mode == VoiceSessionMode.LISTENING) "Listening…" else it.statusHint
            )
        }
    }

    fun interrupt() {
        player.stop()
        turnJob?.cancel()
        if (_uiState.value.isCallActive) {
            _uiState.update {
                it.copy(
                    mode = VoiceSessionMode.LISTENING,
                    liveAssistantCaption = "",
                    statusHint = "Listening…"
                )
            }
        } else {
            recorder.cancel()
            _uiState.update { it.copy(mode = VoiceSessionMode.IDLE) }
        }
    }

    fun endLiveCall() {
        val hadActive = _uiState.value.isCallActive
        val duration = _uiState.value.callSeconds
        val turns = _uiState.value.callTurns
        timerJob?.cancel()
        turnJob?.cancel()
        closeSttWebSocket()
        player.stop()
        player.releaseAudioRouting()
        recorder.cancel()
        _uiState.update {
            it.copy(
                isCallActive = false,
                isMuted = false,
                mode = VoiceSessionMode.IDLE,
                callSeconds = 0,
                liveUserCaption = "",
                liveAssistantCaption = "",
                callEndedSummary = if (hadActive) CallEndedSummary(duration, turns) else it.callEndedSummary,
                statusHint = "Speak naturally in any Indian language"
            )
        }
    }

    // ---------- Shared Turn Runner (SSE + Synced Word-by-Word Captions) ----------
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
                statusHint = if (interactionMode == "call") "Thinking…" else ""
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
            sessionId = _uiState.value.activeSessionId,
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
                isCallMode = true,
                onCaption = { caption ->
                    if (_uiState.value.isCallActive) {
                        _uiState.update { it.copy(liveAssistantCaption = caption, statusHint = "") }
                    }
                },
                onAllCompleted = {
                    if (_uiState.value.isCallActive) {
                        _uiState.update {
                            it.copy(
                                mode = VoiceSessionMode.LISTENING,
                                statusHint = "Listening…"
                            )
                        }
                    }
                },
                onError = {
                    if (_uiState.value.isCallActive) {
                        _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
                    }
                }
            )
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
                                        // Only stream raw text in Chat mode; in Live Call, show word-synced TTS captions!
                                        if (interactionMode == "chat") {
                                            _uiState.update { it.copy(streamingReply = fullText) }
                                        }
                                    }
                                }
                                "audio_chunk", "audio" -> {
                                    val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()
                                    val chunkB64 = obj?.get("audio_base64")?.jsonPrimitive?.content
                                    val chunkText = obj?.get("text")?.jsonPrimitive?.content.orEmpty()
                                    if (!chunkB64.isNullOrBlank()) {
                                        if (interactionMode == "call" && _uiState.value.isCallActive) {
                                            streamedAudioChunks++
                                            _uiState.update { it.copy(mode = VoiceSessionMode.SPEAKING) }
                                            player.enqueueBase64Wav(chunkB64, text = chunkText)
                                        } else {
                                            audioB64 = chunkB64
                                        }
                                    }
                                }
                                "done" -> {
                                    val sid = runCatching {
                                        json.parseToJsonElement(data).jsonObject["session_id"]?.jsonPrimitive?.content
                                    }.getOrNull()
                                    if (!sid.isNullOrBlank()) {
                                        _uiState.update { it.copy(activeSessionId = sid) }
                                        loadSessions()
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
            if (!res.sessionId.isNullOrBlank()) {
                _uiState.update { it.copy(activeSessionId = res.sessionId) }
                loadSessions()
            }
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
                player.markStreamComplete()
            } else if (!audioB64.isNullOrBlank()) {
                _uiState.update { it.copy(mode = VoiceSessionMode.SPEAKING) }
                player.playBase64Wav(
                    audioB64,
                    text = reply,
                    isCallMode = true,
                    onCaption = { caption ->
                        if (_uiState.value.isCallActive) {
                            _uiState.update { it.copy(liveAssistantCaption = caption, statusHint = "") }
                        }
                    },
                    onCompleted = {
                        if (_uiState.value.isCallActive) {
                            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
                        }
                    },
                    onError = {
                        if (_uiState.value.isCallActive) {
                            _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
                        }
                    }
                )
            } else {
                _uiState.update { it.copy(mode = VoiceSessionMode.LISTENING, statusHint = "Listening…") }
            }
        } else {
            _uiState.update { it.copy(mode = VoiceSessionMode.IDLE) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        turnJob?.cancel()
        closeSttWebSocket()
        player.stop()
        player.releaseAudioRouting()
        recorder.cancel()
    }
}
