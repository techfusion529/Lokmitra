package com.techfusion.lokmitra.core.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.techfusion.lokmitra.R

/**
 * Launches Android Credential Manager to retrieve a Google ID token for Firebase Authentication.
 */
object GoogleSignInHelper {

    suspend fun requestGoogleIdToken(activityContext: Context): Result<String> = runCatching {
        val webClientId = activityContext.getString(R.string.default_web_client_id)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        val result = try {
            credentialManager.getCredential(
                request = request,
                context = activityContext
            )
        } catch (_: GetCredentialCancellationException) {
            throw IllegalStateException("Google Sign-In was cancelled")
        } catch (_: NoCredentialException) {
            throw IllegalStateException("No Google account found on this device")
        }

        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } else {
            throw IllegalStateException("Unsupported credential returned by Credential Manager")
        }
    }
}
