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
    @SerialName("include_tts_audio") val includeTtsAudio: Boolean = true,
    @SerialName("tts_speaker") val ttsSpeaker: String? = null,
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
data class VoiceTurnResponseDto(
    @SerialName("reply_text") val replyText: String = "",
    @SerialName("language_code") val languageCode: String = "en-IN",
    val provider: String = "sarvam_token_factory",
    val model: String = "sarvam-105b-conversations",
    @SerialName("matched_scheme_id") val matchedSchemeId: String? = null,
    @SerialName("matched_scheme_name") val matchedSchemeName: String? = null,
    @SerialName("eligibility_hint") val eligibilityHint: String? = null,
    val prism: PrismDecisionDto? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
    @SerialName("audio_mime_type") val audioMimeType: String? = null,
    @SerialName("tts_model") val ttsModel: String? = null,
    @SerialName("tts_speaker") val ttsSpeaker: String? = null
)
