package com.techfusion.lokmitra.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Proposed FastAPI request/response contracts for LokMitra backend integration.
 * Endpoint schemas are subject to alignment when backend services are connected.
 */
@Serializable
data class LoginRequestDto(
    @SerialName("device_id") val deviceId: String,
    @SerialName("preferred_language") val preferredLanguage: String
)

@Serializable
data class LoginResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Long,
    @SerialName("token_type") val tokenType: String = "Bearer"
)

@Serializable
data class CitizenProfileDto(
    @SerialName("citizen_id") val citizenId: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("state") val state: String? = null,
    @SerialName("district") val district: String? = null,
    @SerialName("preferred_language") val preferredLanguage: String = "en"
)

@Serializable
data class SchemeSummaryDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("name") val name: String,
    @SerialName("department") val department: String,
    @SerialName("jurisdiction") val jurisdiction: String,
    @SerialName("state_name") val stateName: String? = null,
    @SerialName("district_names") val districtNames: List<String> = emptyList(),
    @SerialName("district_scope") val districtScope: String? = null,
    @SerialName("category") val category: String,
    @SerialName("benefit_summary") val benefitSummary: String,
    @SerialName("eligibility_summary") val eligibilitySummary: String,
    @SerialName("required_documents") val requiredDocuments: List<String> = emptyList(),
    @SerialName("application_url") val applicationUrl: String? = null,
    @SerialName("last_verified_date") val lastVerifiedDate: String? = null
)

@Serializable
data class SchemeDetailDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("name") val name: String,
    @SerialName("department") val department: String? = null,
    @SerialName("jurisdiction") val jurisdiction: String = "CENTRAL",
    @SerialName("state_name") val stateName: String? = null,
    @SerialName("district_name") val districtName: String? = null,
    @SerialName("category") val category: String = "SOCIAL_SECURITY",
    @SerialName("description") val description: String,
    @SerialName("benefits") val benefits: List<String> = emptyList(),
    @SerialName("eligibility_conditions") val eligibilityConditions: List<String> = emptyList(),
    @SerialName("required_documents") val requiredDocuments: List<String> = emptyList(),
    @SerialName("application_procedure") val applicationProcedure: List<String> = emptyList(),
    @SerialName("official_source_url") val officialSourceUrl: String? = null,
    @SerialName("last_verified_date") val lastVerifiedDate: String? = null,
    @SerialName("freshness_status") val freshnessStatus: String = "VERIFIED"
)

@Serializable
data class DigiLockerSessionRequestDto(
    @SerialName("redirect_uri") val redirectUri: String,
    @SerialName("code_challenge") val codeChallenge: String,
    @SerialName("code_challenge_method") val codeChallengeMethod: String = "S256",
    @SerialName("state") val state: String,
    @SerialName("preferred_language") val preferredLanguage: String = "en"
)

@Serializable
data class DigiLockerSessionResponseDto(
    @SerialName("authorization_url") val authorizationUrl: String,
    @SerialName("state") val state: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Long = 300
)

@Serializable
data class DigiLockerTokenExchangeRequestDto(
    @SerialName("authorization_code") val authorizationCode: String,
    @SerialName("code_verifier") val codeVerifier: String,
    @SerialName("redirect_uri") val redirectUri: String,
    @SerialName("state") val state: String
)

@Serializable
data class DigiLockerTokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Long = 3600,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("scope") val scope: String? = null
)

@Serializable
data class DigiLockerProfileDto(
    @SerialName("full_name") val fullName: String,
    @SerialName("state") val state: String,
    @SerialName("district") val district: String,
    @SerialName("year_of_birth") val yearOfBirth: String? = null,
    @SerialName("masked_reference") val maskedReference: String? = null
)

@Serializable
data class DigiLockerIssuedDocDto(
    @SerialName("uri") val uri: String,
    @SerialName("doc_type") val docType: String,
    @SerialName("name") val name: String,
    @SerialName("issuer") val issuer: String,
    @SerialName("issue_date") val issueDate: String,
    @SerialName("mime_type") val mimeType: String = "application/pdf",
    @SerialName("verified") val verified: Boolean = true
)

@Serializable
data class DigiLockerDocumentsResponseDto(
    @SerialName("connected") val connected: Boolean,
    @SerialName("verified_profile") val verifiedProfile: DigiLockerProfileDto? = null,
    @SerialName("issued_documents") val issuedDocuments: List<DigiLockerIssuedDocDto> = emptyList()
)

@Serializable
data class EligibilityAssessRequestDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("citizen_attributes") val citizenAttributes: Map<String, String> = emptyMap()
)

@Serializable
data class CriterionAssessmentDto(
    @SerialName("criterion_id") val criterionId: String,
    @SerialName("description") val description: String,
    @SerialName("citizen_value") val citizenValue: String? = null,
    @SerialName("required_condition") val requiredCondition: String,
    @SerialName("status") val status: String,
    @SerialName("evidence_status") val evidenceStatus: String,
    @SerialName("explanation") val explanation: String
)

@Serializable
data class EligibilityAssessResponseDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("overall_status") val overallStatus: String,
    @SerialName("criteria") val criteria: List<CriterionAssessmentDto> = emptyList(),
    @SerialName("disclaimer") val disclaimer: String
)

@Serializable
data class DocumentUploadResponseDto(
    @SerialName("document_id") val documentId: String,
    @SerialName("document_type") val documentType: String,
    @SerialName("status") val status: String,
    @SerialName("extracted_fields") val extractedFields: Map<String, String> = emptyMap()
)

@Serializable
data class CreateApplicationRequestDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("notes") val notes: String = ""
)

@Serializable
data class ApplicationSummaryDto(
    @SerialName("application_id") val applicationId: String,
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("scheme_name") val schemeName: String,
    @SerialName("reference_number") val referenceNumber: String,
    @SerialName("workflow_status") val workflowStatus: String,
    @SerialName("completed_steps") val completedSteps: Int,
    @SerialName("total_steps") val totalSteps: Int,
    @SerialName("pending_documents") val pendingDocuments: List<String> = emptyList(),
    @SerialName("next_recommended_action") val nextRecommendedAction: String,
    @SerialName("last_updated") val lastUpdated: String,
    @SerialName("official_portal_url") val officialPortalUrl: String? = null
)

@Serializable
data class VoiceSessionRequestDto(
    @SerialName("preferred_language") val preferredLanguage: String,
    @SerialName("scheme_id") val schemeId: String? = null
)

@Serializable
data class VoiceSessionResponseDto(
    @SerialName("session_id") val sessionId: String,
    @SerialName("room_name") val roomName: String,
    @SerialName("livekit_url") val livekitUrl: String,
    @SerialName("token") val token: String,
    @SerialName("expires_in_seconds") val expiresInSeconds: Long
)

@Serializable
data class ExplainerCueDto(
    @SerialName("start_ms") val startMs: Int = 0,
    @SerialName("end_ms") val endMs: Int = 0,
    @SerialName("text") val text: String = ""
)

@Serializable
data class SchemeExplainerDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("language_code") val languageCode: String,
    @SerialName("bcp47_code") val bcp47Code: String = "en-IN",
    @SerialName("script_text") val scriptText: String = "",
    @SerialName("audio_base64") val audioBase64: String? = null,
    @SerialName("mime_type") val mimeType: String = "audio/wav",
    @SerialName("duration_estimate_seconds") val durationEstimateSeconds: Int = 0,
    @SerialName("captions") val captions: List<ExplainerCueDto> = emptyList(),
    @SerialName("provider") val provider: String = "sarvam_content_studio_live",
    @SerialName("model") val model: String = "bulbul:v3"
)
