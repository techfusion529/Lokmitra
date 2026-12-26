package com.techfusion.lokmitra.core.network

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.techfusion.lokmitra.core.security.AuthSessionToken
import com.techfusion.lokmitra.core.security.TokenStorage
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * Attaches a valid short-lived Firebase ID Bearer token to authenticated FastAPI requests,
 * transparently refreshing it from [FirebaseAuth] when the cached token is missing or expired.
 */
class AuthInterceptor @Inject constructor(
    private val tokenStorage: TokenStorage,
    private val firebaseAuth: FirebaseAuth
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.encodedPath.endsWith("/auth/login")) {
            return chain.proceed(original)
        }

        val tokenValue = resolveValidBearerToken()
        val request = if (!tokenValue.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $tokenValue")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }

    private fun resolveValidBearerToken(): String? {
        val cached = tokenStorage.getToken()
        if (cached != null && !cached.isExpired()) {
            return cached.accessToken
        }

        val currentUser = firebaseAuth.currentUser?.takeIf { !it.isAnonymous } ?: return null
        return runCatching {
            val tokenResult = Tasks.await(currentUser.getIdToken(false))
            val freshToken = tokenResult?.token?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val expMs = tokenResult.expirationTimestamp.takeIf { it > 0L }
                ?: (System.currentTimeMillis() + FALLBACK_TTL_MS)
            tokenStorage.saveToken(
                AuthSessionToken(
                    accessToken = freshToken,
                    expiresAtEpochMillis = expMs
                )
            )
            freshToken
        }.getOrNull()
    }

    private companion object {
        const val FALLBACK_TTL_MS = 55 * 60 * 1000L
    }
}
