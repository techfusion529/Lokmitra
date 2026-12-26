package com.techfusion.lokmitra.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET

@Serializable
data class CurrentUserDto(
    @SerialName("user_id") val userId: String,
    @SerialName("profile_name") val profileName: String? = null,
    @SerialName("auth_mode") val authMode: String = "dev_header"
)

interface LokMitraApiService {
    @GET("api/v1/users/me")
    suspend fun getCurrentUser(): CurrentUserDto
}
