package com.techfusion.lokmitra.data.repository

import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.core.security.DigiLockerSessionStore
import com.techfusion.lokmitra.data.remote.dto.CreateDigiLockerSdkSessionRequestDto
import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsRequestDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HybridDocumentsRepositoryImpl @Inject constructor(
    private val defaultApiService: LokMitraApiService,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val apiConfig: ApiConfig,
    private val sessionStore: DigiLockerSessionStore
) : HybridDocumentsRepository {

    override val isBackendConfigured: Boolean
        get() = sessionStore.getRuntimeConfig().backendBaseUrl.isNotBlank() || !apiConfig.useMockBackend

    private fun resolveApiService(): LokMitraApiService {
        val overrideUrl = sessionStore.getRuntimeConfig().backendBaseUrl.trim()
        if (overrideUrl.isBlank()) return defaultApiService
        val normalized = if (overrideUrl.endsWith("/")) overrideUrl else "$overrideUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaTypeOrNull()!!))
            .build()
            .create(LokMitraApiService::class.java)
    }

    private suspend fun <T> runApiCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: HttpException) {
        Result.failure(IOException(extractApiErrorMessage(e), e))
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun extractApiErrorMessage(e: HttpException): String {
        val rawBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
        if (rawBody.isNotBlank()) {
            val parsed = runCatching {
                val detail = json.parseToJsonElement(rawBody).jsonObject["detail"]
                when {
                    detail == null -> null
                    else -> runCatching { detail.jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
                        ?: runCatching { detail.jsonPrimitive.content }.getOrNull()
                }
            }.getOrNull()
            if (!parsed.isNullOrBlank()) return parsed
        }
        return "Request failed (HTTP ${e.code()}: ${e.message()})"
    }

    override suspend fun getSchemeChecklist(schemeId: String, language: String): Result<SchemeDocumentChecklistResponseDto> =
        runApiCall { resolveApiService().getSchemeDocumentChecklist(schemeId, language) }

    override suspend fun getSchemeReadiness(schemeId: String, language: String): Result<SchemeDocumentReadinessResponseDto> =
        runApiCall { resolveApiService().getSchemeDocumentReadiness(schemeId, language) }

    override suspend fun getSchemeEligibilityReport(schemeId: String, language: String): Result<HybridEligibilityReportDto> =
        runApiCall { resolveApiService().getSchemeEligibilityReport(schemeId, language) }

    override suspend fun createDigiLockerSession(
        schemeId: String?,
        docTypes: List<String>,
        consentGiven: Boolean,
        flow: String
    ): Result<HybridDigiLockerSessionResponseDto> = runApiCall {
        resolveApiService().createDigiLockerSdkSession(
            CreateDigiLockerSdkSessionRequestDto(
                schemeId = schemeId,
                docTypes = docTypes,
                flow = flow,
                consentGiven = consentGiven
            )
        )
    }

    override suspend fun getLatestDigiLockerSession(): Result<HybridDigiLockerSessionResponseDto?> =
        runApiCall { resolveApiService().getLatestDigiLockerSdkSession() }

    override suspend fun getDigiLockerSessionStatus(
        sessionId: String
    ): Result<HybridDigiLockerSessionResponseDto> = runApiCall {
        resolveApiService().getDigiLockerSdkSessionStatus(sessionId)
    }

    override suspend fun retrieveDigiLockerDocuments(
        sessionId: String,
        docTypes: List<String>?
    ): Result<RetrieveDigiLockerDocsResponseDto> = runApiCall {
        resolveApiService().retrieveDigiLockerSdkDocuments(
            sessionId = sessionId,
            request = RetrieveDigiLockerDocsRequestDto(docTypes = docTypes)
        )
    }

    override suspend fun uploadManualDocument(
        documentType: String,
        schemeId: String?,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<UserDocumentDto> = runApiCall {
        val textMedia = "text/plain".toMediaTypeOrNull()
        val fileMedia = (mimeType.ifBlank { "application/octet-stream" }).toMediaTypeOrNull()
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = filename,
            body = bytes.toRequestBody(fileMedia)
        )
        resolveApiService().uploadHybridDocument(
            documentType = documentType.toRequestBody(textMedia),
            schemeId = schemeId?.toRequestBody(textMedia),
            file = part
        )
    }

    override suspend fun reuploadDocument(
        documentId: String,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<UserDocumentDto> = runApiCall {
        val fileMedia = (mimeType.ifBlank { "application/octet-stream" }).toMediaTypeOrNull()
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = filename,
            body = bytes.toRequestBody(fileMedia)
        )
        resolveApiService().reuploadHybridDocument(
            documentId = documentId,
            file = part
        )
    }

    override suspend fun listDocuments(schemeId: String?): Result<List<UserDocumentDto>> =
        runApiCall { resolveApiService().listHybridDocuments(schemeId = schemeId) }

    override suspend fun deleteDocument(documentId: String): Result<Unit> =
        runApiCall { resolveApiService().deleteHybridDocument(documentId) }
}
