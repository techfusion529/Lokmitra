package com.techfusion.lokmitra.feature.onboarding

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.usecase.CompleteOnboardingUseCase
import com.techfusion.lokmitra.testutil.FakeAuthRepository
import com.techfusion.lokmitra.testutil.FakePermissionChecker
import com.techfusion.lokmitra.testutil.FakeProfileRepository
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun googleSignInAndConsentsCompleteOnboarding() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val auth = FakeAuthRepository(activeSession = false)
        val profile = FakeProfileRepository()
        val vm = OnboardingViewModel(
            authRepository = auth,
            profileRepository = profile,
            preferencesRepository = prefs,
            completeOnboardingUseCase = CompleteOnboardingUseCase(prefs, auth),
            permissionChecker = FakePermissionChecker()
        )
        advanceUntilIdle()

        vm.finishOnboarding()
        assertFalse(vm.uiState.value.isCompleted)
        assertNotNull(vm.uiState.value.errorMessage)

        vm.selectLanguage(AppLanguage.HINDI)
        vm.signInWithGoogleIdToken("valid-google-token")
        vm.setVoiceConsent(true)
        vm.setDocumentConsent(true)
        vm.finishOnboarding()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isCompleted)
        assertEquals(AppLanguage.HINDI, vm.uiState.value.selectedLanguage)
    }
}
