package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.CitizenProfile
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    fun observeProfile(language: AppLanguage): Flow<CitizenProfile>

    suspend fun updateProfile(
        displayName: String,
        state: String,
        district: String,
        email: String?
    ): Result<CitizenProfile>

    suspend fun signInWithEmail(
        email: String,
        password: String
    ): Result<CitizenProfile>

    suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String,
        state: String,
        district: String
    ): Result<CitizenProfile>

    suspend fun signInWithGoogle(idToken: String): Result<CitizenProfile>

    suspend fun syncPreferencesToCloud()

    suspend fun clearProfile()
}
