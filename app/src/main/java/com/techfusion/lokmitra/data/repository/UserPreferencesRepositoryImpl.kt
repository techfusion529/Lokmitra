package com.techfusion.lokmitra.data.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.data.local.UserPreferencesDataStore
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: UserPreferencesDataStore
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataStore.preferencesFlow

    override suspend fun setPreferredLanguage(language: AppLanguage) {
        dataStore.setPreferredLanguage(language)
    }

    override suspend fun setThemePreference(theme: ThemePreference) {
        dataStore.setThemePreference(theme)
    }

    override suspend fun setDigiLockerOnboardingCompleted(completed: Boolean) {
        dataStore.setDigiLockerOnboardingCompleted(completed)
    }

    override suspend fun setAppTourCompleted(completed: Boolean) {
        dataStore.setAppTourCompleted(completed)
    }

    override suspend fun completeOnboarding(
        language: AppLanguage,
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ) {
        dataStore.completeOnboarding(
            language = language,
            voiceConsentAccepted = voiceConsentAccepted,
            documentConsentAccepted = documentConsentAccepted
        )
    }

    override suspend fun setConsentSettings(
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ) {
        dataStore.setConsentSettings(
            voiceConsentAccepted = voiceConsentAccepted,
            documentConsentAccepted = documentConsentAccepted
        )
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.setNotificationsEnabled(enabled)
    }

    override suspend fun setNotificationPreferences(
        applicationAlerts: Boolean,
        documentReminders: Boolean,
        schemeRecommendations: Boolean
    ) {
        dataStore.setNotificationPreferences(
            applicationAlerts = applicationAlerts,
            documentReminders = documentReminders,
            schemeRecommendations = schemeRecommendations
        )
    }

    override suspend fun resetSessionPreferences() {
        dataStore.resetSessionPreferences()
    }
}
