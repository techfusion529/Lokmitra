package com.techfusion.lokmitra.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SarvamTranslateRequestDto(
    val text: String,
    @SerialName("source_language_code") val sourceLanguageCode: String = "en-IN",
    @SerialName("target_language_code") val targetLanguageCode: String = "hi-IN",
    val mode: String = "modern-colloquial"
)

@Serializable
data class SarvamTranslateResponseDto(
    @SerialName("translated_text") val translatedText: String,
    @SerialName("source_language_code") val sourceLanguageCode: String,
    @SerialName("target_language_code") val targetLanguageCode: String,
    val model: String = "mayura:v1",
    val provider: String = "sarvam_mayura"
)

@Serializable
data class SarvamStatusResponseDto(
    val configured: Boolean = false,
    @SerialName("active_products") val activeProducts: List<String> = emptyList(),
    @SerialName("cached_scheme_translations") val cachedSchemeTranslations: Int = 0
)

@Serializable
data class SarvamUiStringsRequestDto(
    @SerialName("language_code") val languageCode: String,
    val strings: Map<String, String>
)

@Serializable
data class SarvamUiStringsResponseDto(
    @SerialName("language_code") val languageCode: String = "en-IN",
    val strings: Map<String, String> = emptyMap()
)

@Serializable
data class SarvamTransliterateRequestDto(
    val text: String,
    @SerialName("target_language_code") val targetLanguageCode: String
)

@Serializable
data class SarvamTransliterateResponseDto(
    val original: String = "",
    val transliterated: String = "",
    @SerialName("target_language_code") val targetLanguageCode: String = "en-IN"
)
