package com.techfusion.lokmitra.core.network

import com.techfusion.lokmitra.data.remote.dto.BenefitApplicationDto
import com.techfusion.lokmitra.data.remote.dto.CreateDigiLockerSdkSessionRequestDto
import com.techfusion.lokmitra.data.remote.dto.DictateResponseDto
import com.techfusion.lokmitra.data.remote.dto.StartApplicationRequestDto
import com.techfusion.lokmitra.data.remote.dto.UpdateApplicationRequestDto
import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsRequestDto
import com.techfusion.lokmitra.data.remote.dto.RetrieveDigiLockerDocsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamStatusResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTranslateRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTranslateResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTransliterateRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTransliterateResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamUiStringsRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamUiStringsResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDetailDto
import com.techfusion.lokmitra.data.remote.dto.SchemeExplainerDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeSummaryDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.data.remote.dto.VoiceSttResponseDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTtsRequestDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTtsResponseDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTurnRequestDto
import com.techfusion.lokmitra.data.remote.dto.VoiceTurnResponseDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class CurrentUserDto(
    @SerialName("user_id") val userId: String,
    @SerialName("profile_name") val profileName: String? = null,
    @SerialName("auth_mode") val authMode: String = "dev_header"
)

@Serializable
data class CitizenProfileDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    @SerialName("father_name") val fatherName: String? = null,
    @SerialName("domicile_state") val domicileState: String? = null,
    val district: String? = null,
    @SerialName("employment_status") val employmentStatus: String? = null,
    @SerialName("photo_data_url") val photoDataUrl: String? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
    @SerialName("aadhaar_synced_at") val aadhaarSyncedAt: String? = null
)

@Serializable
data class CitizenProfileUpdateDto(
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    val gender: String? = null,
    @SerialName("father_name") val fatherName: String? = null,
    @SerialName("domicile_state") val domicileState: String? = null,
    val district: String? = null,
    @SerialName("employment_status") val employmentStatus: String? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean? = null
)

interface LokMitraApiService {
    @GET("api/v1/users/me")
    suspend fun getCurrentUser(): CurrentUserDto

    @GET("api/v1/users/profile")
    suspend fun getCitizenProfile(): CitizenProfileDto

    @PUT("api/v1/users/profile")
    suspend fun updateCitizenProfile(@Body request: CitizenProfileUpdateDto): CitizenProfileDto

    @GET("api/v1/sarvam/status")
    suspend fun getSarvamStatus(): SarvamStatusResponseDto

    @POST("api/v1/translate")
    suspend fun translateText(@Body request: SarvamTranslateRequestDto): SarvamTranslateResponseDto

    @POST("api/v1/i18n/ui")
    suspend fun translateUiStrings(@Body request: SarvamUiStringsRequestDto): SarvamUiStringsResponseDto

    @POST("api/v1/transliterate/text")
    suspend fun transliterateText(@Body request: SarvamTransliterateRequestDto): SarvamTransliterateResponseDto

    @GET("api/v1/schemes")
    suspend fun getSchemes(
        @Query("state") state: String? = null,
        @Query("district") district: String? = null,
        @Query("language") language: String = "en"
    ): List<SchemeSummaryDto>

    @GET("api/v1/schemes/{scheme_id}")
    suspend fun getSchemeDetail(
        @Path("scheme_id") schemeId: String,
        @Query("district") district: String? = null,
        @Query("language") language: String = "en"
    ): SchemeDetailDto

    @GET("api/v1/schemes/{scheme_id}/explainer")
    suspend fun getSchemeExplainer(
        @Path("scheme_id") schemeId: String,
        @Query("language") language: String = "en"
    ): SchemeExplainerDto

    @POST("api/v1/documents/digilocker/session")
    suspend fun createDigiLockerSdkSession(
        @Body request: CreateDigiLockerSdkSessionRequestDto
    ): HybridDigiLockerSessionResponseDto

    @GET("api/v1/documents/digilocker/session/latest")
    suspend fun getLatestDigiLockerSdkSession(): HybridDigiLockerSessionResponseDto?

    @GET("api/v1/documents/digilocker/session/{session_id}")
    suspend fun getDigiLockerSdkSessionStatus(
        @Path("session_id") sessionId: String
    ): HybridDigiLockerSessionResponseDto

    @POST("api/v1/documents/digilocker/session/{session_id}/retrieve")
    suspend fun retrieveDigiLockerSdkDocuments(
        @Path("session_id") sessionId: String,
        @Body request: RetrieveDigiLockerDocsRequestDto
    ): RetrieveDigiLockerDocsResponseDto

    @Multipart
    @POST("api/v1/documents/upload")
    suspend fun uploadHybridDocument(
        @Part("document_type") documentType: RequestBody,
        @Part("scheme_id") schemeId: RequestBody?,
        @Part file: MultipartBody.Part
    ): UserDocumentDto

    @Multipart
    @POST("api/v1/documents/{document_id}/reupload")
    suspend fun reuploadHybridDocument(
        @Path("document_id") documentId: String,
        @Part file: MultipartBody.Part
    ): UserDocumentDto

    @GET("api/v1/documents")
    suspend fun listHybridDocuments(
        @Query("scheme_id") schemeId: String? = null,
        @Query("document_type") documentType: String? = null
    ): List<UserDocumentDto>

    @DELETE("api/v1/documents/{document_id}")
    suspend fun deleteHybridDocument(@Path("document_id") documentId: String)

    @GET("api/v1/schemes/{scheme_id}/document-checklist")
    suspend fun getSchemeDocumentChecklist(
        @Path("scheme_id") schemeId: String,
        @Query("language") language: String = "en"
    ): SchemeDocumentChecklistResponseDto

    @GET("api/v1/schemes/{scheme_id}/document-readiness")
    suspend fun getSchemeDocumentReadiness(
        @Path("scheme_id") schemeId: String,
        @Query("language") language: String = "en"
    ): SchemeDocumentReadinessResponseDto

    @GET("api/v1/schemes/{scheme_id}/eligibility-report")
    suspend fun getSchemeEligibilityReport(
        @Path("scheme_id") schemeId: String,
        @Query("language") language: String = "en"
    ): HybridEligibilityReportDto

    @Multipart
    @POST("api/v1/voice/stt")
    suspend fun transcribeVoiceAudio(
        @Part file: MultipartBody.Part,
        @Part("language_code") languageCode: RequestBody? = null,
        @Part("mode") mode: RequestBody? = null
    ): VoiceSttResponseDto

    @Multipart
    @POST("api/v1/voice/dictate")
    suspend fun dictateVoiceAudio(
        @Part file: MultipartBody.Part,
        @Part("language_code") languageCode: RequestBody? = null,
        @Part("context_type") contextType: RequestBody? = null,
        @Part("vocabulary") vocabulary: RequestBody? = null
    ): DictateResponseDto

    @POST("api/v1/voice/turn")
    suspend fun sendVoiceTurn(@Body request: VoiceTurnRequestDto): VoiceTurnResponseDto

    @POST("api/v1/voice/tts")
    suspend fun synthesizeVoiceTts(@Body request: VoiceTtsRequestDto): VoiceTtsResponseDto

    @GET("api/v1/voice/sessions")
    suspend fun listChatSessions(): com.techfusion.lokmitra.data.remote.dto.ChatSessionsListResponseDto

    @POST("api/v1/voice/sessions")
    suspend fun createChatSession(
        @Body request: com.techfusion.lokmitra.data.remote.dto.CreateChatSessionRequestDto
    ): com.techfusion.lokmitra.data.remote.dto.ChatSessionSummaryDto

    @GET("api/v1/voice/sessions/{session_id}")
    suspend fun getChatSession(
        @Path("session_id") sessionId: String
    ): com.techfusion.lokmitra.data.remote.dto.ChatSessionDetailDto

    @DELETE("api/v1/voice/sessions/{session_id}")
    suspend fun deleteChatSession(@Path("session_id") sessionId: String)

    @GET("api/v1/applications")
    suspend fun listApplications(
        @Query("language") language: String = "en"
    ): List<BenefitApplicationDto>

    @POST("api/v1/applications")
    suspend fun startOrResumeApplication(
        @Body request: StartApplicationRequestDto
    ): BenefitApplicationDto

    @retrofit2.http.PATCH("api/v1/applications/{application_id}")
    suspend fun updateApplication(
        @Path("application_id") applicationId: String,
        @Body request: UpdateApplicationRequestDto
    ): BenefitApplicationDto

    @DELETE("api/v1/applications/{application_id}")
    suspend fun deleteApplication(@Path("application_id") applicationId: String)
}
