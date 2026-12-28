package com.techfusion.lokmitra.feature.voice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.MinimalVoiceContextDto
import com.techfusion.lokmitra.data.remote.dto.PrismDecisionDto
import com.techfusion.lokmitra.data.remote.dto.VoiceHistoryTurnDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTurnRequestDto
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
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

data class VoiceMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val text: String,
    val languageCode: String = "en-IN",
    val modelTag: String? = null,
    val prismIntent: String? = null,
    val prismConfidence: Double? = null
)

data class VoiceUiState(
    val mode: VoiceSessionMode = VoiceSessionMode.IDLE,
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val autoDetectLanguage: Boolean = true,
    val liveAmplitude: Float = 0f,
    val liveTranscript: String = "",
    val streamingReply: String = "",
    val messages: List<VoiceMessage> = emptyList(),
    val lastPrism: PrismDecisionDto? = null,
    val matchedSchemeName: String? = null,
    val eligibilityHint: String? = null,
    val errorMessage: String? = null,
    val statusHint: String = "Tap mic to speak in any Indian language"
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
        viewModelScope.launch {
            preferencesRepository.setPreferredLanguage(language)
        }
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun toggleListening() {
        when (_uiState.value.mode) {
            VoiceSessionMode.LISTENING -> stopListeningAndProcess()
            VoiceSessionMode.SPEAKING -> {
                interrupt()
                startListening()
            }
            VoiceSessionMode.THINKING -> {
                turnJob?.cancel()
                startListening()
            }
            VoiceSessionMode.IDLE -> startListening()
        }
    }

    fun startListening() {
        player.stop()
        turnJob?.cancel()
        val ok = recorder.start()
        if (!ok) {
            _uiState.update {
                it.copy(
                    mode = VoiceSessionMode.IDLE,
                    errorMessage = "Could not open microphone. Please grant mic permission or type below."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                mode = VoiceSessionMode.LISTENING,
                errorMessage = null,
                liveTranscript = "",
                streamingReply = "",
                statusHint = "Listening… Tap again when done"
            )
        }
    }

    private fun stopListeningAndProcess() {
        _uiState.update {
            it.copy(
                mode = VoiceSessionMode.THINKING,
                statusHint = "Understanding with Saaras v4…"
            )
        }
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            val wavBytes = withContext(Dispatchers.IO) { recorder.stopAndBuildWav() }
            if (wavBytes.size < 1600) {
                _uiState.update {
                    it.copy(
                        mode = VoiceSessionMode.IDLE,
                        statusHint = "Tap mic to speak in any Indian language"
                    )
                }
                return@launch
            }

            try {
                val reqFile = wavBytes.toRequestBody("audio/wav".toMediaType())
                val filePart = MultipartBody.Part.createFormData("file", "speech.wav", reqFile)
                val langPart = if (_uiState.value.autoDetectLanguage) {
                    null
                } else {
                    _uiState.value.selectedLanguage.bcp47Code.toRequestBody("text/plain".toMediaType())
                }
                val modePart = "transcribe".toRequestBody("text/plain".toMediaType())
                val stt = apiService.transcribeVoiceAudio(filePart, langPart, modePart)
                val transcript = stt.transcript.trim()
                if (transcript.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            mode = VoiceSessionMode.IDLE,
                            errorMessage = "Didn't catch that clearly — please try speaking again."
                        )
                    }
                    return@launch
                }

                // Auto-switch UI language when Saaras detects a different Indian language mid-call
                val detectedAppLang = AppLanguage.fromCode(stt.languageCode)
                if (detectedAppLang != _uiState.value.selectedLanguage) {
                    preferencesRepository.setPreferredLanguage(detectedAppLang)
                }
                _uiState.update {
                    it.copy(
                        liveTranscript = transcript,
                        selectedLanguage = detectedAppLang,
                        statusHint = "Routing with Sarvam Prism…"
                    )
                }
                sendUtteranceInternal(transcript, stt.languageCode)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        mode = VoiceSessionMode.IDLE,
                        errorMessage = e.message ?: "Speech recognition failed. You can also type below."
                    )
                }
            }
        }
    }

    fun sendTextUtterance(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        player.stop()
        turnJob?.cancel()
        val langCode = _uiState.value.selectedLanguage.bcp47Code
        turnJob = viewModelScope.launch {
            sendUtteranceInternal(text, langCode)
        }
    }

    private suspend fun sendUtteranceInternal(utterance: String, languageCode: String) {
        val userMsg = VoiceMessage(
            id = "u_${System.currentTimeMillis()}",
            role = "user",
            text = utterance,
            languageCode = languageCode
        )
        _uiState.update {
            it.copy(
                mode = VoiceSessionMode.THINKING,
                messages = it.messages + userMsg,
                streamingReply = "",
                errorMessage = null,
                statusHint = "Thinking with Sarvam 105B (Token Factory)…"
            )
        }

        val profile = profileRepository.observeProfile(_uiState.value.selectedLanguage).firstOrNull()
        val ctx = MinimalVoiceContextDto(
            firstName = profile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() },
            state = profile?.state?.takeIf { it.isNotBlank() },
            district = profile?.district?.takeIf { it.isNotBlank() },
            ageBand = profile?.computedAge?.let { "$it yrs" }
        )
        val history = _uiState.value.messages.takeLast(8).map {
            VoiceHistoryTurnDto(role = it.role, content = it.text)
        }
        val requestDto = VoiceTurnRequestDto(
            utterance = utterance,
            languageCode = languageCode,
            includeTtsAudio = true,
            history = history,
            context = ctx
        )

        val streamSucceeded = streamVoiceTurnSse(requestDto, languageCode)
        if (!streamSucceeded) {
            fallbackNonStreamingTurn(requestDto, languageCode)
        }
    }

    private suspend fun streamVoiceTurnSse(requestDto: VoiceTurnRequestDto, languageCode: String): Boolean =
        withContext(Dispatchers.IO) {
            val baseUrl = apiConfig.baseUrl.trimEnd('/')
            val bodyJson = json.encodeToString(requestDto)
            val request = Request.Builder()
                .url("$baseUrl/api/v1/voice/turn/stream")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .header("Accept", "text/event-stream")
                .build()

            var fullText = ""
            var prism: PrismDecisionDto? = null
            var audioB64: String? = null
            var matchedName: String? = null
            var eligHint: String? = null
            var gotToken = false

            runCatching {
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    val reader = resp.body?.source() ?: return@withContext false
                    var currentEvent = ""
                    while (!reader.exhausted()) {
                        val line = reader.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                val data = line.removePrefix("data:").trim()
                                if (data.isEmpty()) continue
                                val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: continue
                                when (currentEvent) {
                                    "prism" -> {
                                        prism = runCatching { json.decodeFromString<PrismDecisionDto>(data) }.getOrNull()
                                        _uiState.update { it.copy(lastPrism = prism) }
                                    }
                                    "meta" -> {
                                        matchedName = obj["matched_scheme_name"]?.jsonPrimitive?.content
                                        eligHint = obj["eligibility_hint"]?.jsonPrimitive?.content
                                        _uiState.update {
                                            it.copy(matchedSchemeName = matchedName, eligibilityHint = eligHint)
                                        }
                                    }
                                    "token" -> {
                                        val delta = obj["delta"]?.jsonPrimitive?.content.orEmpty()
                                        if (delta.isNotEmpty()) {
                                            gotToken = true
                                            fullText += delta
                                            _uiState.update {
                                                it.copy(
                                                    streamingReply = fullText,
                                                    statusHint = "Streaming live · sarvam-105b-conversations"
                                                )
                                            }
                                        }
                                    }
                                    "audio" -> {
                                        audioB64 = obj["audio_base64"]?.jsonPrimitive?.content
                                    }
                                    "error" -> {
                                        return@withContext false
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure {
                return@withContext false
            }

            if (!gotToken && fullText.isBlank()) return@withContext false
            finishAssistantReply(fullText.trim(), languageCode, prism, audioB64)
            true
        }

    private suspend fun fallbackNonStreamingTurn(requestDto: VoiceTurnRequestDto, languageCode: String) {
        try {
            val res = apiService.sendVoiceTurn(requestDto)
            _uiState.update {
                it.copy(
                    lastPrism = res.prism,
                    matchedSchemeName = res.matchedSchemeName,
                    eligibilityHint = res.eligibilityHint
                )
            }
            finishAssistantReply(res.replyText, languageCode, res.prism, res.audioBase64)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    mode = VoiceSessionMode.IDLE,
                    streamingReply = "",
                    errorMessage = e.message ?: "Voice assistant is temporarily unavailable."
                )
            }
        }
    }

    private fun finishAssistantReply(
        text: String,
        languageCode: String,
        prism: PrismDecisionDto?,
        audioB64: String?
    ) {
        val assistantMsg = VoiceMessage(
            id = "a_${System.currentTimeMillis()}",
            role = "assistant",
            text = text,
            languageCode = languageCode,
            modelTag = "sarvam-105b-conversations",
            prismIntent = prism?.intent,
            prismConfidence = prism?.confidence
        )
        _uiState.update {
            it.copy(
                messages = it.messages + assistantMsg,
                streamingReply = "",
                statusHint = if (!audioB64.isNullOrBlank()) "Speaking · bulbul:v3" else "Tap mic to reply"
            )
        }
        if (!audioB64.isNullOrBlank()) {
            _uiState.update { it.copy(mode = VoiceSessionMode.SPEAKING) }
            player.playBase64Wav(
                base64Audio = audioB64,
                onCompleted = {
                    _uiState.update {
                        it.copy(
                            mode = VoiceSessionMode.IDLE,
                            statusHint = "Tap mic to reply"
                        )
                    }
                },
                onError = {
                    _uiState.update {
                        it.copy(
                            mode = VoiceSessionMode.IDLE,
                            statusHint = "Tap mic to reply"
                        )
                    }
                }
            )
        } else {
            _uiState.update { it.copy(mode = VoiceSessionMode.IDLE) }
        }
    }

    fun interrupt() {
        player.stop()
        turnJob?.cancel()
        recorder.cancel()
        _uiState.update {
            it.copy(
                mode = VoiceSessionMode.IDLE,
                statusHint = "Paused — tap mic to speak"
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.cancel()
        player.stop()
    }
}
