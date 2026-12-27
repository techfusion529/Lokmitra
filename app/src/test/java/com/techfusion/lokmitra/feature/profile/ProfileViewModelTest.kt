package com.techfusion.lokmitra.feature.profile

import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SandboxSdkInitPayloadDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import com.techfusion.lokmitra.testutil.FakeAuthRepository
import com.techfusion.lokmitra.testutil.FakeFirebaseSync
import com.techfusion.lokmitra.testutil.FakeProfileRepository
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun updateProfileAndThemeAndSignOutWorkCleanly() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val auth = FakeAuthRepository(activeSession = true)
        val profile = FakeProfileRepository()
        val docsRepo = object : HybridDocumentsRepository {
            override val isBackendConfigured = true
            override suspend fun getLatestDigiLockerSession() = Result.success(
                HybridDigiLockerSessionResponseDto("s1", "sbx1", status = "succeeded", sdkInit = SandboxSdkInitPayloadDto("sbx1"))
            )
            override suspend fun getSchemeChecklist(schemeId: String, language: String) = Result.success(SchemeDocumentChecklistResponseDto(schemeId, "T"))
            override suspend fun getSchemeReadiness(schemeId: String, language: String) = Result.success(SchemeDocumentReadinessResponseDto(schemeId))
            override suspend fun getSchemeEligibilityReport(schemeId: String, language: String) = Result.success(HybridEligibilityReportDto(schemeId, "T", "eligible"))
            override suspend fun createDigiLockerSession(schemeId: String?, docTypes: List<String>, consentGiven: Boolean, flow: String) = Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException())
            override suspend fun getDigiLockerSessionStatus(sessionId: String) = Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException())
            override suspend fun retrieveDigiLockerDocuments(sessionId: String, docTypes: List<String>?) = Result.failure<RetrieveDigiLockerDocsResponseDto>(IllegalStateException())
            override suspend fun uploadManualDocument(documentType: String, schemeId: String?, filename: String, mimeType: String, bytes: ByteArray) = Result.failure<UserDocumentDto>(IllegalStateException())
            override suspend fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray) = Result.failure<UserDocumentDto>(IllegalStateException())
            override suspend fun listDocuments(schemeId: String?) = Result.success(emptyList<UserDocumentDto>())
            override suspend fun deleteDocument(documentId: String) = Result.success(Unit)
        }
        val vm = ProfileViewModel(auth, profile, prefs, FakeFirebaseSync(true), docsRepo)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isDigiLockerConnected)

        vm.selectTheme(ThemePreference.DARK)
        vm.saveProfile(
            displayName = "Aarav Sharma",
            state = "Tamil Nadu",
            district = "Chennai",
            email = "aarav@example.com",
            dateOfBirth = "15-08-2003",
            gender = "Male",
            fatherName = "Rajesh Sharma",
            employmentStatus = "student",
            updateExtendedFields = true
        )
        advanceUntilIdle()

        assertEquals(ThemePreference.DARK, vm.uiState.value.preferences.themePreference)
        assertEquals("Aarav Sharma", vm.uiState.value.profile?.displayName)
        assertEquals("Tamil Nadu", vm.uiState.value.profile?.state)
        assertEquals("15-08-2003", vm.uiState.value.profile?.dateOfBirth)
        assertEquals("Male", vm.uiState.value.profile?.gender)
        assertEquals("Rajesh Sharma", vm.uiState.value.profile?.fatherName)
        assertEquals("student", vm.uiState.value.profile?.employmentStatus)

        vm.signOut()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSignedOut)
    }
}
