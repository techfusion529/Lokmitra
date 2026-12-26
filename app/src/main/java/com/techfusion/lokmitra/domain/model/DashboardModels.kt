package com.techfusion.lokmitra.domain.model

enum class JurisdictionType {
    CENTRAL,
    STATE
}

enum class SchemeCategory {
    AGRICULTURE,
    HEALTHCARE,
    HOUSING,
    EDUCATION,
    WOMEN_AND_CHILD,
    SOCIAL_SECURITY
}

enum class ApplicationWorkflowStatus {
    DRAFT,
    DOCUMENT_PENDING,
    UNDER_REVIEW,
    ACTION_REQUIRED,
    SUBMITTED,
    APPROVED
}

enum class PendingActionType {
    CONNECT_DIGILOCKER,
    REUPLOAD_DOCUMENT,
    VERIFY_ELIGIBILITY,
    COMPLETE_APPLICATION
}

enum class SchemeDataSource {
    FASTAPI_BACKEND,
    CURATED_OFFLINE_FALLBACK
}

data class SchemeSummary(
    val id: String,
    val name: String,
    val department: String,
    val jurisdiction: JurisdictionType,
    val stateName: String? = null,
    val districtScope: String? = null,
    val category: SchemeCategory,
    val benefitSummary: String,
    val eligibilitySummary: String,
    val matchLabel: String? = null,
    val isRecommended: Boolean = false,
    val requiredDocuments: List<String> = emptyList(),
    val officialPortalUrl: String? = null,
    val lastVerifiedDate: String? = null
)

data class SchemeDetail(
    val id: String,
    val name: String,
    val department: String,
    val jurisdiction: JurisdictionType,
    val stateName: String? = null,
    val districtName: String? = null,
    val category: SchemeCategory,
    val description: String,
    val benefits: List<String>,
    val eligibilityConditions: List<String>,
    val requiredDocuments: List<String>,
    val applicationProcedure: List<String>,
    val officialSourceUrl: String? = null,
    val lastVerifiedDate: String? = null,
    val freshnessStatus: String = "VERIFIED"
)

data class SchemeCatalogResult(
    val selectedState: String,
    val selectedDistrict: String,
    val schemes: List<SchemeSummary>,
    val centralCount: Int,
    val stateCount: Int,
    val dataSource: SchemeDataSource,
    val syncedAtLabel: String
)

data class ApplicationJourneySummary(
    val applicationId: String,
    val schemeId: String,
    val schemeName: String,
    val referenceNumber: String,
    val status: ApplicationWorkflowStatus,
    val statusLabel: String,
    val completedSteps: Int,
    val totalSteps: Int,
    val pendingDocuments: List<String>,
    val nextRecommendedAction: String,
    val lastUpdatedLabel: String
)

data class PendingAction(
    val id: String,
    val title: String,
    val description: String,
    val actionLabel: String,
    val type: PendingActionType,
    val targetId: String
)

data class ActivityItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestampLabel: String
)

data class HomeDashboardData(
    val citizen: CitizenProfile,
    val pendingActions: List<PendingAction>,
    val discoverSchemes: List<SchemeSummary>,
    val recommendedSchemes: List<SchemeSummary>,
    val activeApplications: List<ApplicationJourneySummary>,
    val recentActivity: List<ActivityItem>,
    val digiLockerConnected: Boolean = false,
    val issuedDocsCount: Int = 0,
    val dataSource: SchemeDataSource = SchemeDataSource.CURATED_OFFLINE_FALLBACK
)
