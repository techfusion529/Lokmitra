package com.techfusion.lokmitra.feature.onboarding

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.network.CitizenProfileDto
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SandboxSdkInitPayloadDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import com.techfusion.lokmitra.domain.usecase.CompleteOnboardingUseCase
import com.techfusion.lokmitra.testutil.FakeAuthRepository
import com.techfusion.lokmitra.testutil.FakeProfileRepository
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun fakeApiService(onboardingCompleted: Boolean = false): LokMitraApiService {
        val dto = CitizenProfileDto(userId = "uid-1", onboardingCompleted = onboardingCompleted)
        return Proxy.newProxyInstance(
            LokMitraApiService::class.java.classLoader,
            arrayOf(LokMitraApiService::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getCitizenProfile", "updateCitizenProfile" -> dto
                else -> error("Unexpected call: ${method.name}")
            }
        } as LokMitraApiService
    }

    private fun fakeDocsRepo(latestStatus: String? = null) = object : HybridDocumentsRepository {
        override val isBackendConfigured = true
        override suspend fun getSchemeChecklist(schemeId: String, language: String) =
            Result.success(SchemeDocumentChecklistResponseDto(schemeId, "Test"))
        override suspend fun getSchemeReadiness(schemeId: String, language: String) =
            Result.success(SchemeDocumentReadinessResponseDto(schemeId))
        override suspend fun getSchemeEligibilityReport(schemeId: String, language: String) =
            Result.success(HybridEligibilityReportDto(schemeId, "Test", "insufficient_evidence"))
        override suspend fun createDigiLockerSession(schemeId: String?, docTypes: List<String>, consentGiven: Boolean, flow: String) =
            Result.success(
                HybridDigiLockerSessionResponseDto(
                    id = "s1",
                    sandboxSessionId = "sbx1",
                    schemeId = schemeId,
                    status = "created",
                    sdkInit = SandboxSdkInitPayloadDto("sbx1")
                )
            )
        override suspend fun getLatestDigiLockerSession(): Result<HybridDigiLockerSessionResponseDto?> =
            Result.success(
                latestStatus?.let {
                    HybridDigiLockerSessionResponseDto(
                        id = "s1",
                        sandboxSessionId = "sbx1",
                        status = it,
                        sdkInit = SandboxSdkInitPayloadDto("sbx1")
                    )
                }
            )
        override suspend fun getDigiLockerSessionStatus(sessionId: String) =
            Result.success(
                HybridDigiLockerSessionResponseDto(
                    id = "s1",
                    sandboxSessionId = "sbx1",
                    status = latestStatus ?: "created",
                    sdkInit = SandboxSdkInitPayloadDto("sbx1")
                )
            )
        override suspend fun retrieveDigiLockerDocuments(sessionId: String, docTypes: List<String>?) =
            Result.success(RetrieveDigiLockerDocsResponseDto("s1", "sbx1"))
        override suspend fun uploadManualDocument(documentType: String, schemeId: String?, filename: String, mimeType: String, bytes: ByteArray) =
            Result.success(UserDocumentDto(id = "d1", documentType = documentType, source = "manual_upload"))
        override suspend fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray) =
            Result.success(UserDocumentDto(id = documentId, documentType = "income_certificate", source = "manual_upload"))
        override suspend fun listDocuments(schemeId: String?) = Result.success(emptyList<UserDocumentDto>())
        override suspend fun deleteDocument(documentId: String) = Result.success(Unit)
    }

    @Test
    fun newUserCompletesTwoStepOnboarding() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val auth = FakeAuthRepository(activeSession = false)
        val profile = FakeProfileRepository()
        val vm = OnboardingViewModel(
            authRepository = auth,
            profileRepository = profile,
            preferencesRepository = prefs,
            completeOnboardingUseCase = CompleteOnboardingUseCase(prefs, auth),
            hybridDocumentsRepository = fakeDocsRepo(latestStatus = null),
            apiService = fakeApiService(onboardingCompleted = false)
        )
        advanceUntilIdle()

        assertEquals(OnboardingStep.LOGIN, vm.uiState.value.step)
        vm.signInWithGoogleIdToken("valid-google-token")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isCompleted)
        assertEquals(OnboardingStep.LANGUAGE, vm.uiState.value.step)

        vm.selectLanguage(AppLanguage.HINDI)
        vm.advanceFromLanguage()
        assertEquals(OnboardingStep.DIGILOCKER, vm.uiState.value.step)

        vm.finishOnboarding(launchDigiLocker = true)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isCompleted)
        assertTrue(vm.uiState.value.openDigiLockerAfterComplete)
        assertEquals(AppLanguage.HINDI, vm.uiState.value.selectedLanguage)
    }

    @Test
    fun returningUserWithDigiLockerSkipsOnboarding() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val auth = FakeAuthRepository(activeSession = false)
        val profile = FakeProfileRepository()
        val vm = OnboardingViewModel(
            authRepository = auth,
            profileRepository = profile,
            preferencesRepository = prefs,
            completeOnboardingUseCase = CompleteOnboardingUseCase(prefs, auth),
            hybridDocumentsRepository = fakeDocsRepo(latestStatus = "succeeded"),
            apiService = fakeApiService(onboardingCompleted = false)
        )
        advanceUntilIdle()

        vm.signInWithGoogleIdToken("valid-google-token")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isCompleted)
        assertFalse(vm.uiState.value.openDigiLockerAfterComplete)
    }
}
