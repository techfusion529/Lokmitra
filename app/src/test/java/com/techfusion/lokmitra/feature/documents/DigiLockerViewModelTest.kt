package com.techfusion.lokmitra.feature.documents

import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SandboxSdkInitPayloadDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DigiLockerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun requiresConsentThenRetrievesDigiLockerDocuments() = runTest {
        val fakeRepo = object : HybridDocumentsRepository {
            override val isBackendConfigured = true
            override suspend fun getSchemeChecklist(schemeId: String) = Result.success(SchemeDocumentChecklistResponseDto(schemeId, "Test"))
            override suspend fun getSchemeReadiness(schemeId: String) = Result.success(SchemeDocumentReadinessResponseDto(schemeId))
            override suspend fun getSchemeEligibilityReport(schemeId: String) = Result.success(HybridEligibilityReportDto(schemeId, "Test", "insufficient_evidence"))
            override suspend fun createDigiLockerSession(schemeId: String?, docTypes: List<String>, consentGiven: Boolean, flow: String) =
                Result.success(
                    HybridDigiLockerSessionResponseDto(
                        id = "s1",
                        sandboxSessionId = "sbx1",
                        schemeId = schemeId,
                        status = "created",
                        sdkInit = SandboxSdkInitPayloadDto("sbx1", hostedUrl = "https://example.com")
                    )
                )
            override suspend fun getDigiLockerSessionStatus(sessionId: String) =
                Result.success(
                    HybridDigiLockerSessionResponseDto(
                        id = "s1",
                        sandboxSessionId = "sbx1",
                        status = "succeeded",
                        sdkInit = SandboxSdkInitPayloadDto("sbx1")
                    )
                )
            override suspend fun retrieveDigiLockerDocuments(sessionId: String, docTypes: List<String>?) =
                Result.success(
                    RetrieveDigiLockerDocsResponseDto(
                        sessionId = "s1",
                        sandboxSessionId = "sbx1",
                        retrieved = listOf(UserDocumentDto("d1", documentType = "aadhaar", source = "digilocker"))
                    )
                )
            override suspend fun uploadManualDocument(documentType: String, schemeId: String?, filename: String, mimeType: String, bytes: ByteArray) =
                Result.success(UserDocumentDto("d2", documentType = documentType, source = "manual_upload"))
            override suspend fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray) =
                Result.success(UserDocumentDto(documentId, documentType = "income_certificate", source = "manual_upload"))
            override suspend fun listDocuments(schemeId: String?) =
                Result.success(listOf(UserDocumentDto("d1", documentType = "aadhaar", source = "digilocker")))
            override suspend fun deleteDocument(documentId: String) = Result.success(Unit)
        }

        val vm = DigiLockerViewModel(fakeRepo)
        vm.initialize("wb-student-scholarship", "WB Scholarship")
        advanceUntilIdle()

        var launched = false
        vm.startDigiLockerSession { launched = true }
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(false, launched)

        vm.setConsent(true)
        vm.startDigiLockerSession { launched = true }
        advanceUntilIdle()
        assertEquals(true, launched)
        assertNull(vm.uiState.value.errorMessage)

        vm.checkStatusAndRetrieve()
        advanceUntilIdle()
        assertEquals("succeeded", vm.uiState.value.activeSession?.status)
        assertEquals(1, vm.uiState.value.retrievedDocuments.size)
    }
}
