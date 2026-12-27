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
            override suspend fun getSchemeChecklist(schemeId: String, language: String) = Result.success(SchemeDocumentChecklistResponseDto(schemeId, "Test"))
            override suspend fun getSchemeReadiness(schemeId: String, language: String) = Result.success(SchemeDocumentReadinessResponseDto(schemeId))
            override suspend fun getSchemeEligibilityReport(schemeId: String, language: String) = Result.success(HybridEligibilityReportDto(schemeId, "Test", "insufficient_evidence"))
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

    @Test
    fun uploadsReplacesAndDeletesManualDocument() = runTest {
        val docs = mutableListOf<UserDocumentDto>()
        val fakeRepo = object : HybridDocumentsRepository {
            override val isBackendConfigured = true
            override suspend fun getSchemeChecklist(schemeId: String, language: String) = Result.success(SchemeDocumentChecklistResponseDto(schemeId, "Test"))
            override suspend fun getSchemeReadiness(schemeId: String, language: String) = Result.success(SchemeDocumentReadinessResponseDto(schemeId))
            override suspend fun getSchemeEligibilityReport(schemeId: String, language: String) = Result.success(HybridEligibilityReportDto(schemeId, "Test", "insufficient_evidence"))
            override suspend fun createDigiLockerSession(schemeId: String?, docTypes: List<String>, consentGiven: Boolean, flow: String) =
                Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException("unused"))
            override suspend fun getDigiLockerSessionStatus(sessionId: String) =
                Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException("unused"))
            override suspend fun retrieveDigiLockerDocuments(sessionId: String, docTypes: List<String>?) =
                Result.failure<RetrieveDigiLockerDocsResponseDto>(IllegalStateException("unused"))
            override suspend fun uploadManualDocument(documentType: String, schemeId: String?, filename: String, mimeType: String, bytes: ByteArray): Result<UserDocumentDto> {
                if (filename == "locked.pdf") return Result.failure(IllegalArgumentException("This PDF is password-protected."))
                val d = UserDocumentDto("m1", documentType = documentType, source = "manual_upload", originalFilename = filename)
                docs.add(d)
                return Result.success(d)
            }
            override suspend fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray): Result<UserDocumentDto> {
                val idx = docs.indexOfFirst { it.id == documentId }
                val updated = docs[idx].copy(originalFilename = filename)
                docs[idx] = updated
                return Result.success(updated)
            }
            override suspend fun listDocuments(schemeId: String?) = Result.success(docs.toList())
            override suspend fun deleteDocument(documentId: String): Result<Unit> {
                docs.removeAll { it.id == documentId }
                return Result.success(Unit)
            }
        }

        val vm = DigiLockerViewModel(fakeRepo)
        vm.initialize("wb-student-scholarship", "WB Scholarship")
        advanceUntilIdle()

        vm.uploadManualDocument("locked.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        advanceUntilIdle()
        assertEquals("This PDF is password-protected.", vm.uiState.value.errorMessage)

        vm.selectUploadDocType("income_certificate")
        vm.uploadManualDocument("income.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.uploadedDocuments.size)
        assertEquals("income.pdf", vm.uiState.value.uploadedDocuments.first().originalFilename)

        vm.reuploadDocument("m1", "income_v2.png", "image/png", byteArrayOf(4, 5))
        advanceUntilIdle()
        assertEquals("income_v2.png", vm.uiState.value.uploadedDocuments.first().originalFilename)

        vm.deleteDocument("m1")
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.uploadedDocuments.size)
    }

    @Test
    fun masksAadhaarPanCertificateAndAccountNumbers() {
        assertEquals("XXXX-XXXX-9012", maskIdValue("1234 5678 9012", groupAadhaar = true))
        assertEquals("XXXX-234F", maskIdValue("ABCDE1234F"))
        assertEquals("XXXX-2021", maskIdValue("6954 / TOO / F / 2021"))
        assertEquals("XXXX-2345", maskIdValue("PY0120200012345"))
    }

    @Test
    fun loadsChecklistReadinessAndEligibilityReport() = runTest {
        val fakeRepo = object : HybridDocumentsRepository {
            override val isBackendConfigured = true
            override suspend fun getSchemeChecklist(schemeId: String, language: String) =
                Result.success(SchemeDocumentChecklistResponseDto(schemeId, "WB Scholarship", listOf("aadhaar")))
            override suspend fun getSchemeReadiness(schemeId: String, language: String) =
                Result.success(SchemeDocumentReadinessResponseDto(schemeId, requiredDocuments = 4, verifiedDocuments = 1, manualReviewDocuments = 1, isReadyForApplication = false))
            override suspend fun getSchemeEligibilityReport(schemeId: String, language: String) =
                Result.success(HybridEligibilityReportDto(schemeId, "WB Scholarship", "insufficient_evidence"))
            override suspend fun createDigiLockerSession(schemeId: String?, docTypes: List<String>, consentGiven: Boolean, flow: String) =
                Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException("unused"))
            override suspend fun getDigiLockerSessionStatus(sessionId: String) =
                Result.failure<HybridDigiLockerSessionResponseDto>(IllegalStateException("unused"))
            override suspend fun retrieveDigiLockerDocuments(sessionId: String, docTypes: List<String>?) =
                Result.failure<RetrieveDigiLockerDocsResponseDto>(IllegalStateException("unused"))
            override suspend fun uploadManualDocument(documentType: String, schemeId: String?, filename: String, mimeType: String, bytes: ByteArray) =
                Result.failure<UserDocumentDto>(IllegalStateException("unused"))
            override suspend fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray) =
                Result.failure<UserDocumentDto>(IllegalStateException("unused"))
            override suspend fun listDocuments(schemeId: String?) = Result.success(emptyList<UserDocumentDto>())
            override suspend fun deleteDocument(documentId: String) = Result.success(Unit)
        }

        val vm = DigiLockerViewModel(fakeRepo)
        vm.initialize("wb-student-scholarship", "WB Scholarship")
        advanceUntilIdle()

        assertEquals(listOf("aadhaar"), vm.uiState.value.checklist?.digilockerAvailableDocTypes)
        assertEquals(false, vm.uiState.value.readiness?.isReadyForApplication)
        assertEquals(1, vm.uiState.value.readiness?.manualReviewDocuments)
        assertEquals("insufficient_evidence", vm.uiState.value.eligibilityReport?.outcome)
    }
}
