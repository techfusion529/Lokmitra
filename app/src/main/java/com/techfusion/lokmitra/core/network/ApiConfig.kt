package com.techfusion.lokmitra.core.network

import com.techfusion.lokmitra.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApiConfig(
    val baseUrl: String = BuildConfig.LOKMITRA_API_BASE_URL,
    val useMockBackend: Boolean = BuildConfig.USE_MOCK_BACKEND,
    val isDebug: Boolean = BuildConfig.DEBUG
) {
    @Inject constructor() : this(
        baseUrl = BuildConfig.LOKMITRA_API_BASE_URL,
        useMockBackend = BuildConfig.USE_MOCK_BACKEND,
        isDebug = BuildConfig.DEBUG
    )
}
