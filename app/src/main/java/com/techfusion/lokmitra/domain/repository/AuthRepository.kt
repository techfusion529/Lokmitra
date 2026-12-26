package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.CitizenProfile

interface AuthRepository {
    suspend fun hasActiveSession(): Boolean
    suspend fun currentUid(): String?
    suspend fun startCitizenSession(preferredLanguage: AppLanguage): Result<CitizenProfile>
    suspend fun signInWithEmail(
        email: String,
        password: String,
        language: AppLanguage
    ): Result<CitizenProfile>
    suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String,
        language: AppLanguage
    ): Result<CitizenProfile>
    suspend fun signInWithGoogleIdToken(
        idToken: String,
        language: AppLanguage
    ): Result<CitizenProfile>
    suspend fun getCurrentCitizen(language: AppLanguage): Result<CitizenProfile>
    suspend fun logout()
}
