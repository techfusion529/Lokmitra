package com.techfusion.lokmitra.core.common

import java.util.Locale

/**
 * All 22 constitutionally recognized scheduled Indian languages + English (23 total),
 * aligned with Sarvam AI's sovereign Indic stack (`Saaras`, `Bulbul`, `Mayura`,
 * `Sarvam Translate`, `Sarvam-105B`, and `Sarvam Vision`).
 */
enum class AppLanguage(
    val code: String,
    val bcp47Code: String,
    val displayName: String,
    val nativeName: String,
    val shortLabel: String,
    val isMvpSupported: Boolean,
    val supportsMayura: Boolean = false,
    val supportsBulbulTts: Boolean = false
) {
    // Core 11 (Mayura + Full Voice & Document Stack)
    ENGLISH("en", "en-IN", "English", "English", "EN", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    HINDI("hi", "hi-IN", "Hindi", "हिन्दी", "हिं", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    BENGALI("bn", "bn-IN", "Bengali", "বাংলা", "বাং", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    GUJARATI("gu", "gu-IN", "Gujarati", "ગુજરાતી", "ગુ", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    KANNADA("kn", "kn-IN", "Kannada", "ಕನ್ನಡ", "ಕ", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    MALAYALAM("ml", "ml-IN", "Malayalam", "മലയാളം", "മ", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    MARATHI("mr", "mr-IN", "Marathi", "मराठी", "म", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    ODIA("od", "od-IN", "Odia", "ଓଡ଼ିଆ", "ଓ", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    PUNJABI("pa", "pa-IN", "Punjabi", "ਪੰਜਾਬੀ", "ਪੰ", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    TAMIL("ta", "ta-IN", "Tamil", "தமிழ்", "த", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),
    TELUGU("te", "te-IN", "Telugu", "తెలుగు", "తె", isMvpSupported = true, supportsMayura = true, supportsBulbulTts = true),

    // Extended 12 Scheduled Indian Languages (Sarvam Translate, Saaras STT, Sarvam Vision)
    ASSAMESE("as", "as-IN", "Assamese", "অসমীয়া", "অ", isMvpSupported = false),
    BODO("brx", "brx-IN", "Bodo", "बड़ो", "ब", isMvpSupported = false),
    DOGRI("doi", "doi-IN", "Dogri", "डोगरी", "डो", isMvpSupported = false),
    KONKANI("kok", "kok-IN", "Konkani", "कोंकणी", "कों", isMvpSupported = false),
    KASHMIRI("ks", "ks-IN", "Kashmiri", "कॉशुर", "कॉ", isMvpSupported = false),
    MAITHILI("mai", "mai-IN", "Maithili", "मैथिली", "मै", isMvpSupported = false),
    MANIPURI("mni", "mni-IN", "Manipuri", "ꯃꯩꯇꯩꯂꯣꯟ", "ম", isMvpSupported = false),
    NEPALI("ne", "ne-IN", "Nepali", "नेपाली", "ने", isMvpSupported = false),
    SANSKRIT("sa", "sa-IN", "Sanskrit", "संस्कृतम्", "सं", isMvpSupported = false),
    SANTALI("sat", "sat-IN", "Santali", "ᱥᱟᱱᱛᱟᱲᱤ", "ᱥ", isMvpSupported = false),
    SINDHI("sd", "sd-IN", "Sindhi", "सिन्धी", "सि", isMvpSupported = false),
    URDU("ur", "ur-IN", "Urdu", "اردو", "ا", isMvpSupported = false);

    fun toLocale(): Locale = Locale.forLanguageTag(code)

    companion object {
        val primaryUiLanguages: List<AppLanguage> = listOf(ENGLISH, HINDI)
        val mvpLanguages: List<AppLanguage> = entries.filter { it.isMvpSupported }
        val extendedLanguages: List<AppLanguage> = entries.filter { !it.isMvpSupported }
        val upcomingLanguages: List<AppLanguage> = extendedLanguages

        fun fromCode(code: String?): AppLanguage {
            if (code.isNullOrBlank()) return ENGLISH
            val normalized = code.trim().lowercase(Locale.US).replace('_', '-')
            val base = normalized.substringBefore('-')
            val mapped = if (base == "or") "od" else base
            return entries.firstOrNull {
                it.code.equals(mapped, ignoreCase = true) ||
                    it.bcp47Code.equals(normalized, ignoreCase = true)
            } ?: ENGLISH
        }
    }
}
