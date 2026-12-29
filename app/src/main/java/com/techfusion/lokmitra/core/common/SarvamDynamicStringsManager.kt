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

    private val translitMemoryCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun ensureLanguageLoaded(language: AppLanguage) {
        if (language == AppLanguage.ENGLISH || language == AppLanguage.HINDI) {
            _overlayFlow.value = language to emptyMap()
            return
        }

        // Permanent delta-only cache: preserve already-translated keys forever across app updates,
        // and only send genuinely NEW or CHANGED English source strings to Sarvam (minimizing API cost!).
        val cachedRaw = prefs.getString(permCacheKey(language), null)
            ?: prefs.getString("ui_map_v15_${language.code}", null)
            ?: prefs.getString("ui_map_v14_${language.code}", null)
            ?: prefs.getString("ui_map_v13_${language.code}", null)
        val cachedMap: MutableMap<String, String> = runCatching {
            if (!cachedRaw.isNullOrBlank()) json.decodeFromString<Map<String, String>>(cachedRaw).toMutableMap()
            else mutableMapOf()
        }.getOrDefault(mutableMapOf())

        val cachedHashRaw = prefs.getString(srcHashKey(language), null)
        val cachedHashes: MutableMap<String, String> = runCatching {
            if (!cachedHashRaw.isNullOrBlank()) json.decodeFromString<Map<String, String>>(cachedHashRaw).toMutableMap()
            else mutableMapOf()
        }.getOrDefault(mutableMapOf())

        // Immediately emit cached map for 0ms flicker-free rendering
        if (cachedMap.isNotEmpty()) {
            _overlayFlow.value = language to toResIdMap(cachedMap)
        }

        if (apiConfig.useMockBackend) return

        val enRes = context.withAppLocale(AppLanguage.ENGLISH).resources
        val placeholdersByKey = mutableMapOf<String, List<String>>()
        val currentHashes = mutableMapOf<String, String>()
        val needSaarthiPin = !prefs.getBoolean(saarthiPinKey(language), false)
        val deltaEntries = buildMap {
            keyToResId.forEach { (key, resId) ->
                val text = runCatching { enRes.getString(resId) }.getOrNull().orEmpty()
                if (text.isBlank()) return@forEach
                val hash = text.hashCode().toString(16)
                currentHashes[key] = hash
                val alreadyCached = cachedMap[key]?.isNotBlank() == true
                val unchanged = cachedHashes[key] == hash || (cachedHashes.isEmpty() && alreadyCached)
                val forceRefreshSaarthi = needSaarthiPin && key.startsWith("saarthi_")
                if (alreadyCached && unchanged && !forceRefreshSaarthi) return@forEach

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

        // 0 missing/changed keys => ZERO network requests, ₹0 Sarvam cost!
        if (deltaEntries.isEmpty()) {
            if (cachedHashes.isEmpty() && currentHashes.isNotEmpty()) {
                prefs.edit { putString(srcHashKey(language), json.encodeToString(currentHashes)) }
            }
            return
        }

        _isTranslating.value = cachedMap.isEmpty()
        try {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resp = apiService.translateUiStrings(
                        SarvamUiStringsRequestDto(
                            languageCode = language.bcp47Code,
                            strings = deltaEntries
                        )
                    )
                    if (resp.strings.isNotEmpty()) {
                        resp.strings.forEach { (key, translated) ->
                            val specs = placeholdersByKey[key]
                            val finalText = if (specs == null) {
                                translated
                            } else {
                                var out = translated
                                var valid = true
                                specs.forEachIndexed { idx, spec ->
                                    val markerRegex = Regex("""__\s*FMT\s*${idx}\s*__""", RegexOption.IGNORE_CASE)
                                    if (markerRegex.containsMatchIn(out)) {
                                        out = markerRegex.replaceFirst(out, Regex.escapeReplacement(spec))
                                    } else {
                                        valid = false
                                    }
                                }
                                if (valid) out else runCatching { enRes.getString(keyToResId[key]!!) }.getOrDefault(translated)
                            }
                            if (finalText.isNotBlank()) {
                                cachedMap[key] = finalText
                                currentHashes[key]?.let { cachedHashes[key] = it }
                            }
                        }
                        prefs.edit {
                            putString(permCacheKey(language), json.encodeToString(cachedMap))
                            putString(srcHashKey(language), json.encodeToString(cachedHashes))
                            putBoolean(saarthiPinKey(language), true)
                        }
                        _overlayFlow.value = language to toResIdMap(cachedMap)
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
        val key = "tr_v3_${language.code}_${clean.hashCode()}"
        translitMemoryCache[key]?.let { return it }
        prefs.getString(key, null)?.let {
            translitMemoryCache[key] = it
            return it
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val out = apiService.transliterateText(
                    SarvamTransliterateRequestDto(
                        text = clean,
                        targetLanguageCode = language.bcp47Code
                    )
                ).transliterated.ifBlank { clean }
                translitMemoryCache[key] = out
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

    private fun permCacheKey(language: AppLanguage): String = "ui_map_perm_${language.code}"
    private fun srcHashKey(language: AppLanguage): String = "ui_src_hash_${language.code}"
    private fun saarthiPinKey(language: AppLanguage): String = "saarthi_pin_v1_${language.code}"
}
