package com.techfusion.lokmitra.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.DispatcherProvider
import com.techfusion.lokmitra.core.security.AuthSessionToken
import com.techfusion.lokmitra.core.security.TokenStorage
import com.techfusion.lokmitra.domain.model.CitizenAuthMode
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.repository.AuthRepository
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase Authentication implementation requiring real authenticated accounts (Google Sign-In /
 * Email) — no anonymous guest fallbacks and no mock citizen identities.
 */
@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val tokenStorage: TokenStorage,
    private val dispatchers: DispatcherProvider
) : AuthRepository {

    override suspend fun hasActiveSession(): Boolean = withContext(dispatchers.io) {
        val user = firebaseAuth.currentUser
        user != null && !user.isAnonymous
    }

    override suspend fun currentUid(): String? = withContext(dispatchers.io) {
        firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid
    }

    override suspend fun startCitizenSession(preferredLanguage: AppLanguage): Result<CitizenProfile> =
        withContext(dispatchers.io) {
            val user = firebaseAuth.currentUser
            if (user != null && !user.isAnonymous) {
                cacheShortLivedToken(user)
                Result.success(user.toCitizenProfile(preferredLanguage))
            } else {
                Result.failure(IllegalStateException("Please sign in with Google to continue."))
            }
        }

    override suspend fun signInWithEmail(
        email: String,
        password: String,
        language: AppLanguage
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        runCatching {
            val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Sign-in succeeded without user record")
            cacheShortLivedToken(user)
            user.toCitizenProfile(language)
        }
    }

    override suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String,
        language: AppLanguage
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        runCatching {
            val trimmedEmail = email.trim()
            val trimmedName = displayName.trim()
            val signedInUser = firebaseAuth.createUserWithEmailAndPassword(trimmedEmail, password)
                .await().user ?: error("Account creation failed")

            if (trimmedName.isNotEmpty()) {
                signedInUser.updateProfile(
                    userProfileChangeRequest { this.displayName = trimmedName }
                ).await()
            }
            cacheShortLivedToken(signedInUser)
            signedInUser.toCitizenProfile(language).copy(
                displayName = trimmedName.ifEmpty { signedInUser.displayName.orEmpty() }
            )
        }
    }

    override suspend fun signInWithGoogleIdToken(
        idToken: String,
        language: AppLanguage
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        runCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val currentUser = firebaseAuth.currentUser

            val signedInUser = if (currentUser != null && currentUser.isAnonymous) {
                try {
                    currentUser.linkWithCredential(credential).await().user
                } catch (_: FirebaseAuthUserCollisionException) {
                    firebaseAuth.signInWithCredential(credential).await().user
                }
            } else {
                firebaseAuth.signInWithCredential(credential).await().user
            } ?: error("Google sign-in failed")

            cacheShortLivedToken(signedInUser)
            signedInUser.toCitizenProfile(language)
        }
    }

    override suspend fun getCurrentCitizen(language: AppLanguage): Result<CitizenProfile> =
        withContext(dispatchers.io) {
            val user = firebaseAuth.currentUser
            if (user != null && !user.isAnonymous) {
                cacheShortLivedToken(user)
                Result.success(user.toCitizenProfile(language))
            } else {
                Result.failure(IllegalStateException("Not signed in. Please sign in with Google."))
            }
        }

    override suspend fun logout() = withContext(dispatchers.io) {
        firebaseAuth.signOut()
        tokenStorage.clear()
    }

    private suspend fun cacheShortLivedToken(user: FirebaseUser) {
        val tokenResult = runCatching { user.getIdToken(false).await() }.getOrNull()
        val tokenValue = tokenResult?.token
        val expirationMillis = tokenResult?.expirationTimestamp?.takeIf { it > 0L }
            ?: (System.currentTimeMillis() + FALLBACK_TOKEN_TTL_MILLIS)
        if (!tokenValue.isNullOrBlank()) {
            tokenStorage.saveToken(
                AuthSessionToken(
                    accessToken = tokenValue,
                    expiresAtEpochMillis = expirationMillis
                )
            )
        }
    }

    private fun FirebaseUser.toCitizenProfile(language: AppLanguage): CitizenProfile {
        val realName = displayName?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: ""
        return CitizenProfile(
            citizenId = uid,
            displayName = realName,
            state = "",
            district = "",
            preferredLanguage = language,
            email = email,
            authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
        )
    }

    private companion object {
        const val FALLBACK_TOKEN_TTL_MILLIS = 55 * 60 * 1000L
    }
}
