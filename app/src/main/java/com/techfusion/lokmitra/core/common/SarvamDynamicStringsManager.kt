package com.techfusion.lokmitra.core.common

import android.content.Context
import androidx.core.content.edit
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.SarvamTransliterateRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamUiStringsRequestDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val FORMAT_SPECIFIER_REGEX = Regex("""%(?:\d+\$)?[sdif]""")

/**
 * Provides one-time, persistently cached Sarvam Translate UI localization for all
 * 21 scheduled Indian languages beyond native `values/strings.xml` (EN) and `values-hi/strings.xml` (HI).
 *
 * Preserves Android format specifiers (`%1$s`, `%1$d`, `%s`, `%d`) by swapping them with
 * safe placeholder tokens before translation and restoring them afterwards.
 */
@Singleton
class SarvamDynamicStringsManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apiService: LokMitraApiService,
    private val apiConfig: ApiConfig,
    private val json: Json
) {
    private val prefs = context.getSharedPreferences("lokmitra_sarvam_i18n", Context.MODE_PRIVATE)

    private val _overlayFlow = MutableStateFlow<Pair<AppLanguage, Map<Int, String>>>(
        AppLanguage.ENGLISH to emptyMap()
    )
    val overlayFlow: StateFlow<Pair<AppLanguage, Map<Int, String>>> = _overlayFlow.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val keyToResId: Map<String, Int> by lazy {
        val ignoredKeys = setOf("default_web_client_id", "voice_provider_livekit")
        R.string::class.java.fields.mapNotNull { field ->
            if (field.name in ignoredKeys) return@mapNotNull null
            runCatching { field.name to field.getInt(null) }.getOrNull()
        }.toMap()
    }

    suspend fun ensureLanguageLoaded(language: AppLanguage) {
        if (language == AppLanguage.ENGLISH || language == AppLanguage.HINDI) {
            _overlayFlow.value = language to emptyMap()
            return
        }

        val cachedRaw = prefs.getString(cacheKey(language), null)
        if (!cachedRaw.isNullOrBlank()) {
            val cachedMap = runCatching { json.decodeFromString<Map<String, String>>(cachedRaw) }.getOrNull()
            if (!cachedMap.isNullOrEmpty()) {
                _overlayFlow.value = language to toResIdMap(cachedMap)
                return
            }
        }

        if (apiConfig.useMockBackend) return

        _isTranslating.value = true
        try {
            withContext(Dispatchers.IO) {
            runCatching {
                val enRes = context.withAppLocale(AppLanguage.ENGLISH).resources
                val placeholdersByKey = mutableMapOf<String, List<String>>()
                val englishEntries = buildMap {
                    keyToResId.forEach { (key, resId) ->
                        val text = runCatching { enRes.getString(resId) }.getOrNull().orEmpty()
                        if (text.isNotBlank()) {
                            val matches = FORMAT_SPECIFIER_REGEX.findAll(text).map { it.value }.toList()
                            if (matches.isEmpty()) {
                                put(key, text)
                            } else {
                                var tokenized = text
                                matches.forEachIndexed { idx, spec ->
                                    tokenized = tokenized.replaceFirst(spec, "__FMT${idx}__")
                                }
                                placeholdersByKey[key] = matches
                                put(key, tokenized)
                            }
                        }
                    }
                }
                val resp = apiService.translateUiStrings(
                    SarvamUiStringsRequestDto(
                        languageCode = language.bcp47Code,
                        strings = englishEntries
                    )
                )
                if (resp.strings.isNotEmpty()) {
                    val restored = resp.strings.mapValues { (key, translated) ->
                        val specs = placeholdersByKey[key] ?: return@mapValues translated
                        var out = translated
                        specs.forEachIndexed { idx, spec ->
                            val markerRegex = Regex("""__\s*FMT\s*${idx}\s*__""", RegexOption.IGNORE_CASE)
                            out = if (markerRegex.containsMatchIn(out)) {
                                markerRegex.replaceFirst(out, Regex.escapeReplacement(spec))
                            } else {
                                return@mapValues runCatching { enRes.getString(keyToResId[key]!!) }.getOrDefault(translated)
                            }
                        }
                        out
                    }
                    prefs.edit { putString(cacheKey(language), json.encodeToString(restored)) }
                    _overlayFlow.value = language to toResIdMap(restored)
                }
            }
            }
        } finally {
            _isTranslating.value = false
        }
    }

    suspend fun transliterateDynamicText(text: String, language: AppLanguage): String {
        val clean = text.trim()
        if (clean.isEmpty() || language == AppLanguage.ENGLISH || apiConfig.useMockBackend) {
            return text
        }
        val key = "tr_${language.code}_${clean.hashCode()}"
        prefs.getString(key, null)?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val out = apiService.transliterateText(
                    SarvamTransliterateRequestDto(
                        text = clean,
                        targetLanguageCode = language.bcp47Code
                    )
                ).transliterated.ifBlank { clean }
                prefs.edit { putString(key, out) }
                out
            }.getOrDefault(clean)
        }
    }

    private fun toResIdMap(raw: Map<String, String>): Map<Int, String> =
        buildMap {
            raw.forEach { (key, value) ->
                val resId = keyToResId[key]
                if (resId != null && value.isNotBlank()) {
                    put(resId, value)
                }
            }
        }

    private fun cacheKey(language: AppLanguage): String = "ui_map_v14_${language.code}"
}
