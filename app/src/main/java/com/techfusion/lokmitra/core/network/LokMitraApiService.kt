package com.techfusion.lokmitra.core.network

import com.techfusion.lokmitra.data.remote.dto.SarvamStatusResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTranslateRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTranslateResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTransliterateRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamTransliterateResponseDto
import com.techfusion.lokmitra.data.remote.dto.SarvamUiStringsRequestDto
import com.techfusion.lokmitra.data.remote.dto.SarvamUiStringsResponseDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

@Serializable
data class CurrentUserDto(
    @SerialName("user_id") val userId: String,
    @SerialName("profile_name") val profileName: String? = null,
    @SerialName("auth_mode") val authMode: String = "dev_header"
)

interface LokMitraApiService {
    @GET("api/v1/users/me")
    suspend fun getCurrentUser(): CurrentUserDto

    @GET("api/v1/sarvam/status")
    suspend fun getSarvamStatus(): SarvamStatusResponseDto

    @POST("api/v1/translate")
    suspend fun translateText(@Body request: SarvamTranslateRequestDto): SarvamTranslateResponseDto

    @POST("api/v1/i18n/ui")
    suspend fun translateUiStrings(@Body request: SarvamUiStringsRequestDto): SarvamUiStringsResponseDto

    @POST("api/v1/transliterate/text")
    suspend fun transliterateText(@Body request: SarvamTransliterateRequestDto): SarvamTransliterateResponseDto
}
