package com.techfusion.lokmitra.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StartApplicationRequestDto(
    @SerialName("scheme_id") val schemeId: String,
    val notes: String? = null
)

@Serializable
data class UpdateApplicationRequestDto(
    val status: String? = null,
    val notes: String? = null
)

@Serializable
data class ApplicationReadinessSummaryDto(
    @SerialName("required_documents") val requiredDocuments: Int = 0,
    @SerialName("verified_documents") val verifiedDocuments: Int = 0,
    @SerialName("is_ready_for_application") val isReadyForApplication: Boolean = false,
    @SerialName("missing_documents") val missingDocuments: List<String> = emptyList()
)

@Serializable
data class BenefitApplicationDto(
    val id: String,
    @SerialName("scheme_id") val schemeId: String,
    @SerialName("scheme_name") val schemeName: String,
    val status: String,
    @SerialName("reference_number") val referenceNumber: String? = null,
    val notes: String? = null,
    @SerialName("submitted_at") val submittedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val resumed: Boolean = false,
    val readiness: ApplicationReadinessSummaryDto = ApplicationReadinessSummaryDto()
)
