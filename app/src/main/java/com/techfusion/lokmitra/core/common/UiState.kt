package com.techfusion.lokmitra.core.common

/**
 * Standard observable UI state wrapper for screens and async sections.
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Empty(val message: String? = null) : UiState<Nothing>
    data class Error(val message: String, val isNetworkError: Boolean = false) : UiState<Nothing>
}
