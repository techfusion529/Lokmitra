package com.techfusion.lokmitra.domain.model

import com.techfusion.lokmitra.core.common.AppLanguage

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val digiLockerOnboardingCompleted: Boolean = false,
    val hasCompletedAppTour: Boolean = false,
    val preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val voiceConsentAccepted: Boolean = false,
    val documentConsentAccepted: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val applicationAlertsEnabled: Boolean = true,
    val documentRemindersEnabled: Boolean = true,
    val schemeRecommendationsEnabled: Boolean = true
)
