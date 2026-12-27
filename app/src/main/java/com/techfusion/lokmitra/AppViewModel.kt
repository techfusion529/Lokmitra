package com.techfusion.lokmitra

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.SarvamDynamicStringsManager
import com.techfusion.lokmitra.domain.model.UserPreferences
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    preferencesRepository: UserPreferencesRepository,
    private val sarvamStringsManager: SarvamDynamicStringsManager
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val uiStringOverlay: StateFlow<Pair<AppLanguage, Map<Int, String>>> =
        sarvamStringsManager.overlayFlow

    val isTranslating: StateFlow<Boolean> =
        sarvamStringsManager.isTranslating

    init {
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.preferredLanguage }
                .distinctUntilChanged()
                .collect { lang -> sarvamStringsManager.ensureLanguageLoaded(lang) }
        }
    }

    suspend fun transliterateText(text: String, language: AppLanguage): String =
        sarvamStringsManager.transliterateDynamicText(text, language)
}
