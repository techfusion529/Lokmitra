package com.techfusion.lokmitra.core.network

import com.techfusion.lokmitra.core.security.DigiLockerSessionStore
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * Rewrites LokMitra FastAPI requests at runtime when the user or developer configures
 * a live FastAPI backend URL in DigiLocker/Backend settings without requiring a rebuild.
 */
class DynamicBackendUrlInterceptor @Inject constructor(
    private val apiConfig: ApiConfig,
    private val digiLockerSessionStore: DigiLockerSessionStore
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val configuredUrl = digiLockerSessionStore.getRuntimeConfig().backendBaseUrl
            .trim()
            .toHttpUrlOrNull()
            ?: return chain.proceed(original)

        if (!apiConfig.isDebug && !configuredUrl.isHttps) {
            throw IllegalStateException("Production FastAPI backend URL must use HTTPS.")
        }

        val updatedUrl = original.url.newBuilder()
            .scheme(configuredUrl.scheme)
            .host(configuredUrl.host)
            .port(configuredUrl.port)
            .build()

        return chain.proceed(
            original.newBuilder()
                .url(updatedUrl)
                .build()
        )
    }
}
