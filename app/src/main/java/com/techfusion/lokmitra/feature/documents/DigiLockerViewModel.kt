package com.techfusion.lokmitra.feature.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.data.remote.dto.HybridDigiLockerSessionResponseDto
import com.techfusion.lokmitra.data.remote.dto.HybridEligibilityReportDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentChecklistResponseDto
import com.techfusion.lokmitra.data.remote.dto.SchemeDocumentReadinessResponseDto
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DigiLockerUiState(
    val schemeId: String? = null,
    val schemeName: String = "Identity Verification",
    val selectedAssessmentSchemeId: String? = null,
    val consentGiven: Boolean = false,
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val isDocumentsLoading: Boolean = false,
    val isAssessmentLoading: Boolean = false,
    val selectedUploadDocType: String = "income_certificate",
    val activeSession: HybridDigiLockerSessionResponseDto? = null,
    val retrievedDocuments: List<UserDocumentDto> = emptyList(),
    val uploadedDocuments: List<UserDocumentDto> = emptyList(),
    val checklist: SchemeDocumentChecklistResponseDto? = null,
    val readiness: SchemeDocumentReadinessResponseDto? = null,
    val eligibilityReport: HybridEligibilityReportDto? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class DigiLockerViewModel @Inject constructor(
    private val repository: HybridDocumentsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DigiLockerUiState())
    val uiState: StateFlow<DigiLockerUiState> = _uiState.asStateFlow()

    fun initialize(schemeId: String?, schemeName: String?) {
        val cleanId = schemeId?.takeIf { s -> s.isNotBlank() }
        _uiState.update {
            it.copy(
                schemeId = cleanId,
                selectedAssessmentSchemeId = cleanId ?: it.selectedAssessmentSchemeId,
                schemeName = schemeName?.takeIf { s -> s.isNotBlank() } ?: it.schemeName
            )
        }
        refreshDocuments()
        if (cleanId != null) {
            refreshSchemeAssessment(cleanId)
        }
        viewModelScope.launch {
            repository.getLatestDigiLockerSession().onSuccess { latest ->
                if (latest != null) {
                    _uiState.update {
                        it.copy(
                            activeSession = latest,
                            consentGiven = latest.status == "succeeded" || it.consentGiven
                        )
                    }
                }
            }
        }
    }

    private var assessmentLanguage: String = "en"

    fun selectAssessmentScheme(schemeId: String, language: String = assessmentLanguage) {
        assessmentLanguage = language
        _uiState.update { it.copy(selectedAssessmentSchemeId = schemeId, errorMessage = null) }
        refreshSchemeAssessment(schemeId, language)
    }

    fun refreshSchemeAssessment(
        targetSchemeId: String? = _uiState.value.selectedAssessmentSchemeId,
        language: String = assessmentLanguage
    ) {
        assessmentLanguage = language
        val id = targetSchemeId?.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(isAssessmentLoading = true) }
        viewModelScope.launch {
            try {
                repository.getSchemeChecklist(id, language).onSuccess { c ->
                    _uiState.update { it.copy(checklist = c) }
                }
                repository.getSchemeReadiness(id, language).onSuccess { r ->
                    _uiState.update { it.copy(readiness = r) }
                }
                repository.getSchemeEligibilityReport(id, language).onSuccess { rep ->
                    _uiState.update { it.copy(eligibilityReport = rep) }
                }
            } finally {
                _uiState.update { it.copy(isAssessmentLoading = false) }
            }
        }
    }

    fun setConsent(given: Boolean) {
        _uiState.update { it.copy(consentGiven = given, errorMessage = null) }
    }

    fun selectUploadDocType(docType: String) {
        _uiState.update { it.copy(selectedUploadDocType = docType, errorMessage = null) }
    }

    fun reportLaunchError(message: String) {
        _uiState.update { it.copy(isLoading = false, statusMessage = null, errorMessage = message) }
    }

    fun refreshDocuments() {
        val schemeId = _uiState.value.schemeId
        _uiState.update { it.copy(isDocumentsLoading = true) }
        viewModelScope.launch {
            try {
                repository.listDocuments(schemeId).onSuccess { docs ->
                    _uiState.update {
                        it.copy(
                            retrievedDocuments = docs.filter { d -> d.source == "digilocker" },
                            uploadedDocuments = docs.filter { d -> d.source != "digilocker" }
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isDocumentsLoading = false) }
            }
        }
        refreshSchemeAssessment()
    }

    fun startDigiLockerSession(onLaunchPayload: (HybridDigiLockerSessionResponseDto) -> Unit) {
        val snap = _uiState.value
        if (!snap.consentGiven) {
            _uiState.update { it.copy(errorMessage = "Please confirm explicit consent before connecting DigiLocker.") }
            return
        }
        _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            repository.createDigiLockerSession(
                schemeId = snap.schemeId,
                docTypes = listOf("aadhaar", "pan", "driving_licence"),
                consentGiven = true,
                flow = "signin"
            ).fold(
                onSuccess = { session ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activeSession = session,
                            statusMessage = "Complete verification inside DigiLocker, then tap Check Status."
                        )
                    }
                    onLaunchPayload(session)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Unable to connect DigiLocker right now."
                        )
                    }
                }
            )
        }
    }

    fun checkStatusAndRetrieve() {
        val sessionId = _uiState.value.activeSession?.id ?: return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            repository.getDigiLockerSessionStatus(sessionId).fold(
                onSuccess = { updated ->
                    _uiState.update { it.copy(activeSession = updated) }
                    if (updated.status == "succeeded") {
                        retrieveConsented(sessionId)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                statusMessage = "Status: ${updated.status.replace('_', ' ')}"
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Status check failed.") }
                }
            )
        }
    }

    fun uploadManualDocument(filename: String, mimeType: String, bytes: ByteArray) {
        val snap = _uiState.value
        if (bytes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Selected file is empty.") }
            return
        }
        _uiState.update { it.copy(isUploading = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            repository.uploadManualDocument(
                documentType = snap.selectedUploadDocType,
                schemeId = snap.schemeId,
                filename = filename,
                mimeType = mimeType,
                bytes = bytes
            ).fold(
                onSuccess = { doc ->
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            statusMessage = "Uploaded ${doc.documentType.replace('_', ' ')} for review."
                        )
                    }
                    refreshDocuments()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            errorMessage = err.message ?: "Unable to upload document."
                        )
                    }
                }
            )
        }
    }

    fun reuploadDocument(documentId: String, filename: String, mimeType: String, bytes: ByteArray) {
        if (bytes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Selected file is empty.") }
            return
        }
        _uiState.update { it.copy(isUploading = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            repository.reuploadDocument(
                documentId = documentId,
                filename = filename,
                mimeType = mimeType,
                bytes = bytes
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            statusMessage = "Document replaced successfully."
                        )
                    }
                    refreshDocuments()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            errorMessage = err.message ?: "Unable to replace document."
                        )
                    }
                }
            )
        }
    }

    fun deleteDocument(documentId: String) {
        _uiState.update { it.copy(isUploading = true, errorMessage = null) }
        viewModelScope.launch {
            repository.deleteDocument(documentId).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            statusMessage = "Document removed."
                        )
                    }
                    refreshDocuments()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            errorMessage = err.message ?: "Unable to remove document."
                        )
                    }
                }
            )
        }
    }

    private fun retrieveConsented(sessionId: String) {
        viewModelScope.launch {
            repository.retrieveDigiLockerDocuments(sessionId).fold(
                onSuccess = { result ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Retrieved ${result.retrieved.size} consented document(s) from DigiLocker."
                        )
                    }
                    refreshDocuments()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Retrieval failed.") }
                }
            )
        }
    }
}
