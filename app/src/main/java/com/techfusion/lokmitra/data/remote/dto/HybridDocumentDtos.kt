package com.techfusion.lokmitra.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class CreateDigiLockerSdkSessionRequestDto(
    @SerialName("scheme_id") val schemeId: String? = null,
    @SerialName("doc_types") val docTypes: List<String> = emptyList(),
    @SerialName("flow") val flow: String = "signin",
    @SerialName("redirect_url") val redirectUrl: String? = null,
    @SerialName("consent_given") val consentGiven: Boolean,
    @SerialName("purpose") val purpose: String = "Retrieve user-consented identity documents for scheme eligibility verification."
)

@Serializable
data class SandboxSdkInitPayloadDto(
    @SerialName("session_id") val sessionId: String,
    @SerialName("api_key") val apiKey: String = "",
    @SerialName("environment") val environment: String = "sandbox",
    @SerialName("flow") val flow: String = "signin",
    @SerialName("doc_types") val docTypes: List<String> = emptyList(),
    @SerialName("redirect_url") val redirectUrl: String? = null,
    @SerialName("hosted_url") val hostedUrl: String? = null
)

@Serializable
data class HybridDigiLockerSessionResponseDto(
    @SerialName("id") val id: String,
    @SerialName("sandbox_session_id") val sandboxSessionId: String,
    @SerialName("scheme_id") val schemeId: String? = null,
    @SerialName("status") val status: String, // created | pending | succeeded | failed | expired
    @SerialName("requested_doc_types") val requestedDocTypes: List<String> = emptyList(),
    @SerialName("unsupported_doc_types") val unsupportedDocTypes: List<String> = emptyList(),
    @SerialName("consented_doc_types") val consentedDocTypes: List<String> = emptyList(),
    @SerialName("retrieved_doc_types") val retrievedDocTypes: List<String> = emptyList(),
    @SerialName("sdk_init") val sdkInit: SandboxSdkInitPayloadDto,
    @SerialName("error_code") val errorCode: String? = null,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null
)

@Serializable
data class RetrieveDigiLockerDocsRequestDto(
    @SerialName("doc_types") val docTypes: List<String>? = null
)

@Serializable
data class RetrieveDigiLockerDocsResponseDto(
    @SerialName("session_id") val sessionId: String,
    @SerialName("sandbox_session_id") val sandboxSessionId: String,
    @SerialName("retrieved") val retrieved: List<UserDocumentDto> = emptyList(),
    @SerialName("skipped_already_retrieved") val skippedAlreadyRetrieved: List<String> = emptyList(),
    @SerialName("skipped_unconsented_or_unsupported") val skippedUnconsentedOrUnsupported: List<String> = emptyList()
)

@Serializable
data class UserDocumentDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("scheme_id") val schemeId: String? = null,
    @SerialName("document_type") val documentType: String,
    @SerialName("source") val source: String, // digilocker | manual_upload
    @SerialName("original_filename") val originalFilename: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    @SerialName("file_size_bytes") val fileSizeBytes: Long? = null,
    @SerialName("digilocker_session_id") val digilockerSessionId: String? = null,
    @SerialName("digilocker_document_reference") val digilockerDocumentReference: String? = null,
    @SerialName("issuer_name") val issuerName: String? = null,
    @SerialName("status") val status: String = "pending",
    @SerialName("verification_status") val verificationStatus: String = "not_started",
    @SerialName("extracted_data") val extractedData: Map<String, JsonElement>? = null,
    @SerialName("validation_errors") val validationErrors: List<String>? = null,
    @SerialName("verification_details") val verificationDetails: Map<String, JsonElement>? = null,
    @SerialName("uploaded_at") val uploadedAt: String? = null,
    @SerialName("retrieved_at") val retrievedAt: String? = null,
    @SerialName("verified_at") val verifiedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null
)

@Serializable
data class ChecklistDocumentItemDto(
    @SerialName("document_type") val documentType: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("description") val description: String,
    @SerialName("mandatory") val mandatory: Boolean = true,
    @SerialName("accepted_formats") val acceptedFormats: List<String> = emptyList(),
    @SerialName("digilocker_supported") val digilockerSupported: Boolean = false,
    @SerialName("digilocker_doc_type") val digilockerDocType: String? = null,
    @SerialName("recommended_source") val recommendedSource: String = "manual_upload",
    @SerialName("status") val status: String = "pending",
    @SerialName("verification_status") val verificationStatus: String = "not_started",
    @SerialName("source") val source: String? = null,
    @SerialName("document_id") val documentId: String? = null,
    @SerialName("validation_errors") val validationErrors: List<String> = emptyList()
)

@Serializable
data class SchemeDocumentChecklistResponseDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("scheme_name") val schemeName: String,
    @SerialName("digilocker_available_doc_types") val digilockerAvailableDocTypes: List<String> = emptyList(),
    @SerialName("items") val items: List<ChecklistDocumentItemDto> = emptyList()
)

@Serializable
data class SchemeDocumentReadinessResponseDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("required_documents") val requiredDocuments: Int = 0,
    @SerialName("verified_documents") val verifiedDocuments: Int = 0,
    @SerialName("pending_documents") val pendingDocuments: Int = 0,
    @SerialName("manual_review_documents") val manualReviewDocuments: Int = 0,
    @SerialName("rejected_documents") val rejectedDocuments: Int = 0,
    @SerialName("optional_missing_documents") val optionalMissingDocuments: List<String> = emptyList(),
    @SerialName("is_ready_for_application") val isReadyForApplication: Boolean = false,
    @SerialName("missing_documents") val missingDocuments: List<String> = emptyList(),
    @SerialName("items") val items: List<ChecklistDocumentItemDto> = emptyList()
)

@Serializable
data class HybridCriterionEvaluationDto(
    @SerialName("criterion_id") val criterionId: String,
    @SerialName("requirement") val requirement: String,
    @SerialName("extracted_value") val extractedValue: JsonElement? = null,
    @SerialName("evidence_source") val evidenceSource: String? = null,
    @SerialName("verification_status") val verificationStatus: String = "missing",
    @SerialName("result") val result: String = "evidence_missing",
    @SerialName("explanation") val explanation: String = ""
)

@Serializable
data class HybridEligibilityReportDto(
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("scheme_name") val schemeName: String,
    @SerialName("outcome") val outcome: String,
    @SerialName("required_documents") val requiredDocuments: List<String> = emptyList(),
    @SerialName("available_documents") val availableDocuments: List<String> = emptyList(),
    @SerialName("missing_documents") val missingDocuments: List<String> = emptyList(),
    @SerialName("contradictions") val contradictions: List<String> = emptyList(),
    @SerialName("criteria") val criteria: List<HybridCriterionEvaluationDto> = emptyList(),
    @SerialName("disclaimer") val disclaimer: String = "",
    @SerialName("evaluated_at") val evaluatedAt: String = ""
)
