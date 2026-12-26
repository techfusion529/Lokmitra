package com.techfusion.lokmitra.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.IndiaLocations
import com.techfusion.lokmitra.core.permissions.MicrophonePermissionStatus
import com.techfusion.lokmitra.core.permissions.PermissionChecker
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import com.techfusion.lokmitra.domain.usecase.CompleteOnboardingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val signedInProfile: CitizenProfile? = null,
    val isSigningIn: Boolean = false,
    val state: String = IndiaLocations.states.first(),
    val district: String = IndiaLocations.districtsFor(IndiaLocations.states.first()).first(),
    val micPermissionStatus: MicrophonePermissionStatus = MicrophonePermissionStatus.NOT_REQUESTED,
    val voiceConsentAccepted: Boolean = false,
    val documentConsentAccepted: Boolean = false,
    val isSaving: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val completeOnboardingUseCase: CompleteOnboardingUseCase,
    private val permissionChecker: PermissionChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val hasSession = authRepository.hasActiveSession()
            val existingProfile = if (hasSession) {
                profileRepository.observeProfile(prefs.preferredLanguage).first()
            } else null

            _uiState.update {
                it.copy(
                    selectedLanguage = prefs.preferredLanguage,
                    signedInProfile = existingProfile,
                    state = existingProfile?.state?.takeIf { s -> s.isNotBlank() } ?: it.state,
                    district = existingProfile?.district?.takeIf { d -> d.isNotBlank() } ?: it.district,
                    micPermissionStatus = if (permissionChecker.isMicrophoneGranted()) {
                        MicrophonePermissionStatus.GRANTED
                    } else {
                        MicrophonePermissionStatus.NOT_REQUESTED
                    }
                )
            }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
    }

    fun selectState(state: String) {
        val defaultDistrict = IndiaLocations.districtsFor(state).firstOrNull().orEmpty()
        _uiState.update { it.copy(state = state, district = defaultDistrict) }
    }

    fun selectDistrict(district: String) {
        _uiState.update { it.copy(district = district) }
    }

    fun setVoiceConsent(accepted: Boolean) {
        _uiState.update { it.copy(voiceConsentAccepted = accepted, errorMessage = null) }
    }

    fun setDocumentConsent(accepted: Boolean) {
        _uiState.update { it.copy(documentConsentAccepted = accepted, errorMessage = null) }
    }

    fun onMicrophonePermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                micPermissionStatus = if (granted) {
                    MicrophonePermissionStatus.GRANTED
                } else {
                    MicrophonePermissionStatus.DENIED
                }
            )
        }
    }

    fun signInWithGoogleIdToken(idToken: String) {
        val lang = _uiState.value.selectedLanguage
        _uiState.update { it.copy(isSigningIn = true, errorMessage = null) }
        viewModelScope.launch {
            authRepository.signInWithGoogleIdToken(idToken, lang).fold(
                onSuccess = { profile ->
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            signedInProfile = profile,
                            state = profile.state.ifBlank { it.state },
                            district = profile.district.ifBlank { it.district }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSigningIn = false, errorMessage = err.message ?: "Google Sign-In failed.")
                    }
                }
            )
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(isSigningIn = false, errorMessage = message) }
    }

    fun finishOnboarding() {
        val snapshot = _uiState.value
        if (snapshot.signedInProfile == null) {
            _uiState.update { it.copy(errorMessage = "Please sign in with Google to continue.") }
            return
        }
        if (!snapshot.voiceConsentAccepted || !snapshot.documentConsentAccepted) {
            _uiState.update { it.copy(errorMessage = "Please accept both privacy consents to continue.") }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val profile = snapshot.signedInProfile
            profileRepository.updateProfile(
                displayName = profile.displayName,
                state = snapshot.state,
                district = snapshot.district,
                email = profile.email
            )
            completeOnboardingUseCase(
                language = snapshot.selectedLanguage,
                voiceConsentAccepted = snapshot.voiceConsentAccepted,
                documentConsentAccepted = snapshot.documentConsentAccepted
            ).fold(
                onSuccess = {
                    preferencesRepository.setDigiLockerOnboardingCompleted(true)
                    _uiState.update { it.copy(isSaving = false, isCompleted = true) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = err.message ?: "Unable to finish onboarding.")
                    }
                }
            )
        }
    }
}
