package com.techfusion.lokmitra.feature.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.BenefitApplicationDto
import com.techfusion.lokmitra.data.remote.dto.StartApplicationRequestDto
import com.techfusion.lokmitra.data.remote.dto.UpdateApplicationRequestDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ApplicationsUiState(
    val applications: List<BenefitApplicationDto> = emptyList(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ApplicationsViewModel @Inject constructor(
    private val apiService: LokMitraApiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(ApplicationsUiState())
    val uiState: StateFlow<ApplicationsUiState> = _uiState.asStateFlow()

    fun loadApplications(language: String = "en") {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiService.listApplications(language) }
                .onSuccess { list ->
                    _uiState.update { it.copy(applications = list, isLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Could not load applications.")
                    }
                }
        }
    }

    fun startOrResume(schemeId: String, notes: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            runCatching {
                apiService.startOrResumeApplication(StartApplicationRequestDto(schemeId = schemeId, notes = notes))
            }.onSuccess { app ->
                _uiState.update { state ->
                    val updated = listOf(app) + state.applications.filterNot { it.id == app.id }
                    state.copy(
                        applications = updated,
                        isMutating = false,
                        statusMessage = if (app.resumed) "resumed" else "started"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = err.message ?: "Could not save application.")
                }
            }
        }
    }

    fun markSubmitted(applicationId: String) {
        updateStatus(applicationId, "submitted", "submitted")
    }

    fun withdraw(applicationId: String) {
        updateStatus(applicationId, "withdrawn", "withdrawn")
    }

    private fun updateStatus(applicationId: String, newStatus: String, messageKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            runCatching {
                apiService.updateApplication(applicationId, UpdateApplicationRequestDto(status = newStatus))
            }.onSuccess { updatedApp ->
                _uiState.update { state ->
                    val updated = state.applications.map { if (it.id == updatedApp.id) updatedApp else it }
                    state.copy(applications = updated, isMutating = false, statusMessage = messageKey)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = err.message ?: "Could not update application.")
                }
            }
        }
    }

    fun deleteDraft(applicationId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            runCatching { apiService.deleteApplication(applicationId) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            applications = state.applications.filterNot { it.id == applicationId },
                            isMutating = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isMutating = false, errorMessage = err.message ?: "Could not remove application.")
                    }
                }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
