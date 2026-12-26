package com.techfusion.lokmitra.feature.splash

import com.techfusion.lokmitra.domain.model.UserPreferences
import com.techfusion.lokmitra.testutil.FakeAuthRepository
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SplashViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `routes to Onboarding when onboarding is not completed`() = runTest {
        val prefsRepo = FakeUserPreferencesRepository(UserPreferences(onboardingCompleted = false))
        val authRepo = FakeAuthRepository(activeSession = true)
        val viewModel = SplashViewModel(prefsRepo, authRepo)

        viewModel.resolveStartupDestination(minimumSplashMillis = 0L)

        assertEquals(SplashNavigationState.ToOnboarding, viewModel.navigationState.value)
    }

    @Test
    fun `routes to Onboarding when onboarding is completed but session is missing`() = runTest {
        val prefsRepo = FakeUserPreferencesRepository(UserPreferences(onboardingCompleted = true))
        val authRepo = FakeAuthRepository(activeSession = false)
        val viewModel = SplashViewModel(prefsRepo, authRepo)

        viewModel.resolveStartupDestination(minimumSplashMillis = 0L)

        assertEquals(SplashNavigationState.ToOnboarding, viewModel.navigationState.value)
    }

    @Test
    fun `routes to Home when onboarding is completed and session is active`() = runTest {
        val prefsRepo = FakeUserPreferencesRepository(
            UserPreferences(onboardingCompleted = true, digiLockerOnboardingCompleted = true)
        )
        val authRepo = FakeAuthRepository(activeSession = true)
        val viewModel = SplashViewModel(prefsRepo, authRepo)

        viewModel.resolveStartupDestination(minimumSplashMillis = 0L)

        assertEquals(SplashNavigationState.ToHome, viewModel.navigationState.value)
    }

    @Test
    fun `routes to Onboarding when DigiLocker onboarding is not completed`() = runTest {
        val prefsRepo = FakeUserPreferencesRepository(
            UserPreferences(onboardingCompleted = true, digiLockerOnboardingCompleted = false)
        )
        val authRepo = FakeAuthRepository(activeSession = true)
        val viewModel = SplashViewModel(prefsRepo, authRepo)

        viewModel.resolveStartupDestination(minimumSplashMillis = 0L)

        assertEquals(SplashNavigationState.ToOnboarding, viewModel.navigationState.value)
    }
}
