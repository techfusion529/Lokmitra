package com.techfusion.lokmitra.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.network.CitizenProfileUpdateDto
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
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

enum class OnboardingStep {
    LOGIN,
    LANGUAGE,
    DIGILOCKER
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.LOGIN,
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val signedInProfile: CitizenProfile? = null,
    val isSigningIn: Boolean = false,
    val isCheckingAccount: Boolean = false,
    val isSaving: Boolean = false,
    val isCompleted: Boolean = false,
    val openDigiLockerAfterComplete: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val completeOnboardingUseCase: CompleteOnboardingUseCase,
    private val hybridDocumentsRepository: HybridDocumentsRepository,
    private val apiService: LokMitraApiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val hasSession = authRepository.hasActiveSession()
            if (hasSession) {
                val profile = profileRepository.observeProfile(prefs.preferredLanguage).first()
                _uiState.update {
                    it.copy(
                        selectedLanguage = prefs.preferredLanguage,
                        signedInProfile = profile,
                        step = OnboardingStep.LANGUAGE
                    )
                }
            } else {
                _uiState.update { it.copy(selectedLanguage = prefs.preferredLanguage, step = OnboardingStep.LOGIN) }
            }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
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
                            isCheckingAccount = true,
                            signedInProfile = profile
                        )
                    }
                    checkReturningUserAndRoute(profile, lang)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSigningIn = false, errorMessage = err.message ?: "Google Sign-In failed.")
                    }
                }
            )
        }
    }

    private suspend fun checkReturningUserAndRoute(profile: CitizenProfile, lang: AppLanguage) {
        val remoteProfile = runCatching { apiService.getCitizenProfile() }.getOrNull()
        val latestDl = hybridDocumentsRepository.getLatestDigiLockerSession().getOrNull()
        val dlConnected = latestDl?.status == "succeeded"
        val isReturning = (remoteProfile?.onboardingCompleted == true) || dlConnected

        // Hydrate backend profile (including Aadhaar photo!) into local DataStore immediately
        runCatching { profileRepository.syncProfileFromBackend() }

        if (isReturning) {
            completeOnboardingUseCase(
                language = lang,
                voiceConsentAccepted = true,
                documentConsentAccepted = true
            )
            preferencesRepository.setDigiLockerOnboardingCompleted(true)
            preferencesRepository.setAppTourCompleted(true)
            _uiState.update {
                it.copy(
                    isCheckingAccount = false,
                    isCompleted = true,
                    openDigiLockerAfterComplete = false
                )
            }
        } else {
            // New user -> Step 1: Saarthi-guided Language Picker
            _uiState.update {
                it.copy(
                    isCheckingAccount = false,
                    step = OnboardingStep.LANGUAGE
                )
            }
        }
    }

    fun advanceFromLanguage() {
        _uiState.update { it.copy(step = OnboardingStep.DIGILOCKER, errorMessage = null) }
    }

    fun backToLanguage() {
        _uiState.update { it.copy(step = OnboardingStep.LANGUAGE, errorMessage = null) }
    }

    fun finishOnboarding(launchDigiLocker: Boolean) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching {
                apiService.updateCitizenProfile(
                    CitizenProfileUpdateDto(
                        fullName = snapshot.signedInProfile?.displayName?.takeIf { it.isNotBlank() },
                        onboardingCompleted = true
                    )
                )
            }
            completeOnboardingUseCase(
                language = snapshot.selectedLanguage,
                voiceConsentAccepted = true,
                documentConsentAccepted = true
            )
            preferencesRepository.setDigiLockerOnboardingCompleted(true)
            _uiState.update {
                it.copy(
                    isSaving = false,
                    isCompleted = true,
                    openDigiLockerAfterComplete = launchDigiLocker
                )
            }
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(isSigningIn = false, isCheckingAccount = false, errorMessage = message) }
    }
}
