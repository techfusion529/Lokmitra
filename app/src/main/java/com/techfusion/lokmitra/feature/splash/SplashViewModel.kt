package com.techfusion.lokmitra.feature.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SplashNavigationState {
    data object Loading : SplashNavigationState
    data object ToOnboarding : SplashNavigationState
    data object ToHome : SplashNavigationState
}

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _navigationState = MutableStateFlow<SplashNavigationState>(SplashNavigationState.Loading)
    val navigationState: StateFlow<SplashNavigationState> = _navigationState.asStateFlow()

    fun resolveStartupDestination(minimumSplashMillis: Long = DEFAULT_SPLASH_DURATION_MS) {
        if (_navigationState.value != SplashNavigationState.Loading) return

        viewModelScope.launch {
            if (minimumSplashMillis > 0L) {
                delay(minimumSplashMillis)
            }
            val prefs = preferencesRepository.preferences.first()
            val hasSession = authRepository.hasActiveSession()

            _navigationState.value = if (
                prefs.onboardingCompleted &&
                prefs.digiLockerOnboardingCompleted &&
                hasSession
            ) {
                SplashNavigationState.ToHome
            } else {
                SplashNavigationState.ToOnboarding
            }
        }
    }

    companion object {
        const val DEFAULT_SPLASH_DURATION_MS = 1200L
    }
}
