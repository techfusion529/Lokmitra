package com.techfusion.lokmitra.core.common

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }
val LocalSarvamTransliterator = staticCompositionLocalOf<suspend (String, AppLanguage) -> String> {
    { text, _ -> text }
}

/**
 * Transliterates a dynamic string (such as citizen name or city) into the selected Indian
 * language script using Sarvam AI (cached persistently so each value is converted once).
 */
@Composable
fun rememberSarvamScriptText(text: String, language: AppLanguage): String {
    val transliterate = LocalSarvamTransliterator.current
    val state = androidx.compose.runtime.produceState(initialValue = text, key1 = text, key2 = language) {
        value = if (language == AppLanguage.ENGLISH || text.isBlank()) {
            text
        } else {
            transliterate(text, language)
        }
    }
    return state.value
}

/**
 * Preserves the Activity [ContextWrapper] chain (required by Hilt's `hiltViewModel()` and
 * Activity-scoped APIs) while supplying locale-specific [Resources] for immediate EN/HI switching.
 */
private class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

/**
 * Provides a localized [ContextWrapper], [Configuration], and [Resources]
 * scoped to the selected [AppLanguage] so Compose `stringResource(...)` updates immediately
 * when the citizen switches between English and Hindi.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    stringOverrides: Map<Int, String> = emptyMap(),
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current

    val baseLocalizedResources = remember(baseContext, language) {
        baseContext.withAppLocale(language).resources
    }
    val localizedResources = remember(baseLocalizedResources, stringOverrides) {
        if (stringOverrides.isEmpty()) baseLocalizedResources
        else SarvamOverlayResources(baseLocalizedResources, stringOverrides)
    }
    val localizedContext = remember(baseContext, localizedResources) {
        LocalizedContextWrapper(baseContext, localizedResources)
    }
    val localizedConfig = remember(baseConfiguration, language) {
        Configuration(baseConfiguration).apply {
            setLocale(language.toLocale())
        }
    }

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalResources provides localizedResources,
        content = content
    )
}

fun Context.withAppLocale(language: AppLanguage): Context {
    val locale = language.toLocale()
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    return createConfigurationContext(config)
}

/**
 * Wraps Android [Resources] so every `stringResource(R.string.*)` call seamlessly returns
 * the Sarvam-translated string when available, falling back to native Android resources.
 */
@Suppress("DEPRECATION")
class SarvamOverlayResources(
    private val base: Resources,
    private val overrides: Map<Int, String>
) : Resources(base.assets, base.displayMetrics, base.configuration) {

    override fun getString(id: Int): String = overrides[id] ?: base.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any?): String {
        val template = overrides[id] ?: return base.getString(id, *formatArgs)
        return runCatching { String.format(base.configuration.locales[0], template, *formatArgs) }
            .getOrElse { base.getString(id, *formatArgs) }
    }

    override fun getText(id: Int): CharSequence = overrides[id] ?: base.getText(id)

    override fun getText(id: Int, def: CharSequence?): CharSequence =
        overrides[id] ?: base.getText(id, def)
}
