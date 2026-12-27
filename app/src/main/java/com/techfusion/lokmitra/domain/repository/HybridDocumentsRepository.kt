package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto

interface HybridDocumentsRepository {
    val isBackendConfigured: Boolean

    suspend fun getSchemeChecklist(schemeId: String, language: String = "en"): Result<SchemeDocumentChecklistResponseDto>

    suspend fun getSchemeReadiness(schemeId: String, language: String = "en"): Result<SchemeDocumentReadinessResponseDto>

    suspend fun getSchemeEligibilityReport(schemeId: String, language: String = "en"): Result<HybridEligibilityReportDto>

    suspend fun createDigiLockerSession(
        schemeId: String?,
        docTypes: List<String>,
        consentGiven: Boolean,
        flow: String = "signin"
    ): Result<HybridDigiLockerSessionResponseDto>

    suspend fun getLatestDigiLockerSession(): Result<HybridDigiLockerSessionResponseDto?> =
        Result.success(null)

    suspend fun getDigiLockerSessionStatus(
        sessionId: String
    ): Result<HybridDigiLockerSessionResponseDto>

    suspend fun retrieveDigiLockerDocuments(
        sessionId: String,
        docTypes: List<String>? = null
    ): Result<RetrieveDigiLockerDocsResponseDto>

    suspend fun uploadManualDocument(
        documentType: String,
        schemeId: String?,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<UserDocumentDto>

    suspend fun reuploadDocument(
        documentId: String,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<UserDocumentDto>

    suspend fun listDocuments(schemeId: String? = null): Result<List<UserDocumentDto>>

    suspend fun deleteDocument(documentId: String): Result<Unit>
}
