package com.techfusion.lokmitra.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.data.remote.firebase.FirebaseProfileSyncContract
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val profile: CitizenProfile? = null,
    val preferences: UserPreferences = UserPreferences(),
    val isFirebaseSynced: Boolean = false,
    val isDigiLockerConnected: Boolean = false,
    val isSaving: Boolean = false,
    val isSignedOut: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val firebaseSync: FirebaseProfileSyncContract,
    private val hybridDocumentsRepository: HybridDocumentsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(isFirebaseSynced = firebaseSync.isFirebaseConfigured))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            profileRepository.syncProfileFromBackend()
        }
        refreshDigiLockerStatus()
        viewModelScope.launch {
            val lang = preferencesRepository.preferences.first().preferredLanguage
            combine(
                profileRepository.observeProfile(lang),
                preferencesRepository.preferences
            ) { profile, prefs -> profile to prefs }
                .collect { (profile, prefs) ->
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            preferences = prefs,
                            isFirebaseSynced = firebaseSync.isFirebaseConfigured
                        )
                    }
                }
        }
    }

    fun refreshDigiLockerStatus() {
        viewModelScope.launch {
            hybridDocumentsRepository.getLatestDigiLockerSession().onSuccess { latest ->
                _uiState.update { it.copy(isDigiLockerConnected = latest?.status == "succeeded") }
            }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setPreferredLanguage(language)
            profileRepository.syncPreferencesToCloud()
        }
    }

    fun selectTheme(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(theme)
            profileRepository.syncPreferencesToCloud()
        }
    }

    fun saveProfile(
        displayName: String,
        state: String,
        district: String,
        email: String?,
        dateOfBirth: String? = null,
        gender: String? = null,
        fatherName: String? = null,
        employmentStatus: String? = null,
        updateExtendedFields: Boolean = false
    ) {
        _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            profileRepository.updateProfile(
                displayName = displayName,
                state = state,
                district = district,
                email = email,
                dateOfBirth = dateOfBirth,
                gender = gender,
                fatherName = fatherName,
                employmentStatus = employmentStatus,
                updateExtendedFields = updateExtendedFields
            ).fold(
                onSuccess = { updated ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            profile = updated,
                            statusMessage = "Profile saved and synced."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = err.message ?: "Unable to update profile.")
                    }
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.logout()
            profileRepository.clearProfile()
            preferencesRepository.resetSessionPreferences()
            _uiState.update { it.copy(isSignedOut = true) }
        }
    }
}
