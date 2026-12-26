package com.techfusion.lokmitra.domain.model

enum class DigiLockerConnectionStatus {
    NOT_CONNECTED,
    AUTHORIZING,
    CONNECTED,
    ERROR
}

enum class DigiLockerMode {
    BACKEND_SIMULATED,
    LIVE_OAUTH_PKCE
}

data class DigiLockerRuntimeConfig(
    val backendBaseUrl: String = "",
    val clientId: String = "",
    val authBaseUrl: String = "https://digilocker.meripehchaan.gov.in/"
) {
    val isLiveConfigured: Boolean
        get() = backendBaseUrl.isNotBlank() || clientId.isNotBlank()
}

data class DigiLockerVerifiedProfile(
    val fullName: String,
    val state: String,
    val district: String,
    val yearOfBirth: String? = null,
    val maskedReference: String? = null
)

data class DigiLockerDocument(
    val uri: String,
    val docType: String,
    val name: String,
    val issuer: String,
    val issueDate: String,
    val verified: Boolean = true,
    val verificationStatus: String = "",
    val mimeType: String = "application/pdf"
)

data class DigiLockerConnectionState(
    val status: DigiLockerConnectionStatus = DigiLockerConnectionStatus.NOT_CONNECTED,
    val mode: DigiLockerMode = DigiLockerMode.BACKEND_SIMULATED,
    val connectedAtLabel: String? = null,
    val tokenExpiresAtEpochMs: Long? = null,
    val verifiedProfile: DigiLockerVerifiedProfile? = null,
    val issuedDocuments: List<DigiLockerDocument> = emptyList(),
    val errorMessage: String? = null
)

sealed interface DigiLockerConnectResult {
    data class LaunchBrowserOAuth(
        val authorizationUri: String,
        val state: String
    ) : DigiLockerConnectResult

    data class Connected(
        val connectionState: DigiLockerConnectionState
    ) : DigiLockerConnectResult

    data object SetupRequired : DigiLockerConnectResult
}
