package com.techfusion.lokmitra.core.auth

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates deep-link OAuth 2.0 PKCE callbacks (`lokmitra://digilocker/callback`)
 * forwarded from MainActivity without holding Activity references.
 */
@Singleton
class DigiLockerOAuthCoordinator @Inject constructor() {

    private val _pendingCallbackUri = MutableStateFlow<Uri?>(null)
    val pendingCallbackUri: StateFlow<Uri?> = _pendingCallbackUri.asStateFlow()

    fun onIncomingCallbackUri(uri: Uri?) {
        if (uri == null) return
        if (uri.scheme == "lokmitra" && uri.host == "digilocker") {
            _pendingCallbackUri.value = uri
        }
    }

    fun consumeCallbackUri() {
        _pendingCallbackUri.value = null
    }
}
