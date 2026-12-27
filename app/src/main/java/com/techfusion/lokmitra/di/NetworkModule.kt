package com.techfusion.lokmitra.di

import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.AuthInterceptor
import com.techfusion.lokmitra.core.network.DynamicBackendUrlInterceptor
import com.techfusion.lokmitra.core.network.LokMitraApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideApiConfig(): ApiConfig = ApiConfig()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        apiConfig: ApiConfig,
        authInterceptor: AuthInterceptor,
        dynamicBackendUrlInterceptor: DynamicBackendUrlInterceptor
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(dynamicBackendUrlInterceptor)
            .addInterceptor(authInterceptor)

        if (apiConfig.isDebug) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("X-User-Id")
            }
            builder.addInterceptor(logging)
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideLokMitraApiService(
        apiConfig: ApiConfig,
        okHttpClient: OkHttpClient,
        json: Json
    ): LokMitraApiService {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(apiConfig.baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(LokMitraApiService::class.java)
    }
}
