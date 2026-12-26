package com.techfusion.lokmitra.feature.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.IndiaLocations
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCatalogResult
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDetail
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.SchemesRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoverUiState(
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val selectedState: String = IndiaLocations.states.first(),
    val selectedDistrict: String = IndiaLocations.districtsFor(IndiaLocations.states.first()).first(),
    val searchQuery: String = "",
    val selectedJurisdiction: JurisdictionType? = null,
    val selectedCategory: SchemeCategory? = null,
    val catalogState: UiState<SchemeCatalogResult> = UiState.Loading,
    val activeDetail: SchemeDetail? = null
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val schemesRepository: SchemesRepository,
    private val profileRepository: ProfileRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.preferredLanguage }
                .distinctUntilChanged()
                .collect { lang ->
                    val profile = profileRepository.observeProfile(lang).first()
                    _uiState.update {
                        it.copy(
                            selectedLanguage = lang,
                            selectedState = profile.state.ifBlank { it.selectedState },
                            selectedDistrict = profile.district.ifBlank { it.selectedDistrict }
                        )
                    }
                    loadSchemes()
                }
        }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadSchemes()
    }

    fun selectJurisdiction(jurisdiction: JurisdictionType?) {
        _uiState.update { it.copy(selectedJurisdiction = jurisdiction) }
        loadSchemes()
    }

    fun selectCategory(category: SchemeCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
        loadSchemes()
    }

    fun selectLocation(state: String, district: String) {
        _uiState.update { it.copy(selectedState = state, selectedDistrict = district) }
        loadSchemes()
    }

    fun openSchemeDetail(schemeId: String) {
        val snap = _uiState.value
        viewModelScope.launch {
            schemesRepository.getSchemeDetail(
                schemeId = schemeId,
                state = snap.selectedState,
                district = snap.selectedDistrict,
                language = snap.selectedLanguage
            ).onSuccess { detail ->
                _uiState.update { it.copy(activeDetail = detail) }
            }
        }
    }

    fun dismissDetail() {
        _uiState.update { it.copy(activeDetail = null) }
    }

    fun refresh() = loadSchemes()

    private fun loadSchemes() {
        val snap = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(catalogState = UiState.Loading) }
            schemesRepository.fetchSchemesForLocation(
                state = snap.selectedState,
                district = snap.selectedDistrict,
                language = snap.selectedLanguage,
                query = snap.searchQuery,
                jurisdiction = snap.selectedJurisdiction,
                category = snap.selectedCategory
            ).fold(
                onSuccess = { res -> _uiState.update { it.copy(catalogState = UiState.Success(res)) } },
                onFailure = { err ->
                    _uiState.update { it.copy(catalogState = UiState.Error(err.message ?: "Unable to fetch schemes.")) }
                }
            )
        }
    }
}
