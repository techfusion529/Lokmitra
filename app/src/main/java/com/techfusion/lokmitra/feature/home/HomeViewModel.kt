package com.techfusion.lokmitra.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.domain.model.HomeDashboardData
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import com.techfusion.lokmitra.domain.usecase.GetHomeDashboardUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val selectedCategory: SchemeCategory? = null,
    val bookmarkedSchemeIds: Set<String> = emptySet(),
    val dashboardState: UiState<HomeDashboardData> = UiState.Loading
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getHomeDashboardUseCase: GetHomeDashboardUseCase,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.preferredLanguage }
                .distinctUntilChanged()
                .collect { lang ->
                    _uiState.update { it.copy(selectedLanguage = lang) }
                    loadDashboard(lang)
                }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
    }

    fun selectCategory(category: SchemeCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun toggleBookmark(schemeId: String) {
        _uiState.update { state ->
            val updated = if (schemeId in state.bookmarkedSchemeIds) {
                state.bookmarkedSchemeIds - schemeId
            } else {
                state.bookmarkedSchemeIds + schemeId
            }
            state.copy(bookmarkedSchemeIds = updated)
        }
    }

    fun refresh() = loadDashboard(_uiState.value.selectedLanguage)

    private fun loadDashboard(language: AppLanguage) {
        viewModelScope.launch {
            _uiState.update { it.copy(dashboardState = UiState.Loading) }
            getHomeDashboardUseCase(language).fold(
                onSuccess = { data -> _uiState.update { it.copy(dashboardState = UiState.Success(data)) } },
                onFailure = { err ->
                    _uiState.update { it.copy(dashboardState = UiState.Error(err.message ?: "Unable to load schemes.")) }
                }
            )
        }
    }
}
