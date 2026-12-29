package com.techfusion.lokmitra.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VoiceSttResponseDto(
    val transcript: String = "",
    @SerialName("language_code") val languageCode: String = "en-IN",
    val model: String = "saaras:v4",
    val provider: String = "sarvam_saaras"
)

@Serializable
data class VoiceHistoryTurnDto(
    val role: String,
    val content: String
)

@Serializable
data class MinimalVoiceContextDto(
    @SerialName("first_name") val firstName: String? = null,
    val state: String? = null,
    val district: String? = null,
    @SerialName("age_band") val ageBand: String? = null,
    @SerialName("verified_document_types") val verifiedDocumentTypes: List<String> = emptyList()
)

@Serializable
data class VoiceTurnRequestDto(
    val utterance: String,
    @SerialName("language_code") val languageCode: String = "en-IN",
    @SerialName("scheme_id") val schemeId: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("include_tts_audio") val includeTtsAudio: Boolean = true,
    @SerialName("tts_speaker") val ttsSpeaker: String? = null,
    @SerialName("interaction_mode") val interactionMode: String = "chat",
    val history: List<VoiceHistoryTurnDto> = emptyList(),
    val context: MinimalVoiceContextDto = MinimalVoiceContextDto()
)

@Serializable
data class PrismDecisionDto(
    val intent: String = "general_help",
    val confidence: Double = 0.0,
    val probabilities: Map<String, Double> = emptyMap(),
    @SerialName("urgency_score") val urgencyScore: Double = 0.0,
    val model: String = "sarvam-prism",
    @SerialName("input_tokens") val inputTokens: Int = 0
)

@Serializable
data class A2UIKpiItemDto(
    val label: String = "",
    val value: String = "",
    val tone: String = "neutral"
)

@Serializable
data class A2UILinkItemDto(
    val label: String = "",
    val url: String = "",
    val meta: String = ""
)

@Serializable
data class A2UIComponentDto(
    val type: String = "",
    val title: String? = null,
    val subtitle: String? = null,
    val badge: String? = null,
    @SerialName("image_key") val imageKey: String? = null,
    val summary: String? = null,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val items: List<String> = emptyList()
)

@Serializable
data class A2UISurfaceDto(
    val version: String = "a2ui/1.0",
    @SerialName("surface_id") val surfaceId: String = "",
    @SerialName("agent_name") val agentName: String = "Saarthi",
    val components: kotlinx.serialization.json.JsonArray = kotlinx.serialization.json.JsonArray(emptyList())
)

@Serializable
data class VoiceTurnResponseDto(
    @SerialName("reply_text") val replyText: String = "",
    @SerialName("language_code") val languageCode: String = "en-IN",
    val provider: String = "sarvam_token_factory",
    val model: String = "sarvam-105b-conversations",
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("matched_scheme_id") val matchedSchemeId: String? = null,
    @SerialName("matched_scheme_name") val matchedSchemeName: String? = null,
    @SerialName("eligibility_hint") val eligibilityHint: String? = null,
    val prism: PrismDecisionDto? = null,
    val a2ui: A2UISurfaceDto? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
    @SerialName("audio_mime_type") val audioMimeType: String? = null,
    @SerialName("tts_model") val ttsModel: String? = null,
    @SerialName("tts_speaker") val ttsSpeaker: String? = null
)

@Serializable
data class VoiceTtsRequestDto(
    val text: String,
    @SerialName("language_code") val languageCode: String = "en-IN",
    val speaker: String? = null,
    val pace: Float = 1.0f
)

@Serializable
data class VoiceTtsResponseDto(
    @SerialName("audio_base64") val audioBase64: String = "",
    @SerialName("mime_type") val mimeType: String = "audio/wav",
    val model: String = "bulbul:v3",
    val speaker: String = "shubh"
)

@Serializable
data class ChatSessionSummaryDto(
    val id: String = "",
    val title: String = "New conversation",
    val mode: String = "chat",
    @SerialName("language_code") val languageCode: String = "en-IN",
    @SerialName("message_count") val messageCount: Int = 0,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ChatSessionsListResponseDto(
    val sessions: List<ChatSessionSummaryDto> = emptyList()
)

@Serializable
data class CreateChatSessionRequestDto(
    val title: String? = null,
    val mode: String = "chat",
    @SerialName("language_code") val languageCode: String = "en-IN"
)

@Serializable
data class PersistedChatMessageDto(
    val id: String = "",
    val role: String = "user",
    val text: String = "",
    @SerialName("language_code") val languageCode: String = "en-IN",
    @SerialName("model_tag") val modelTag: String? = null,
    val a2ui: A2UISurfaceDto? = null,
    val prism: PrismDecisionDto? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ChatSessionDetailDto(
    val id: String = "",
    val title: String = "New conversation",
    val mode: String = "chat",
    @SerialName("language_code") val languageCode: String = "en-IN",
    val messages: List<PersistedChatMessageDto> = emptyList()
)

@Serializable
data class DictateResponseDto(
    val text: String = "",
    val transcript: String = "",
    @SerialName("corrections_count") val correctionsCount: Int = 0,
    @SerialName("language_code") val languageCode: String = "en-IN",
    val model: String = "dictate-v1",
    val provider: String = "sarvam_dictate"
)
