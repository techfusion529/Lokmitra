package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setPreferredLanguage(language: AppLanguage)
    suspend fun setThemePreference(theme: ThemePreference)
    suspend fun setDigiLockerOnboardingCompleted(completed: Boolean)
    suspend fun setAppTourCompleted(completed: Boolean)
    suspend fun completeOnboarding(
        language: AppLanguage,
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    )
    suspend fun setConsentSettings(
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    )
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setNotificationPreferences(
        applicationAlerts: Boolean,
        documentReminders: Boolean,
        schemeRecommendations: Boolean
    )
    suspend fun resetSessionPreferences()
}
