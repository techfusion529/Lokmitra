package com.techfusion.lokmitra.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.CitizenAuthMode
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.lokMitraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lokmitra_user_preferences"
)

data class StoredCitizenProfileData(
    val displayName: String? = null,
    val state: String? = null,
    val district: String? = null,
    val email: String? = null,
    val authMode: CitizenAuthMode = CitizenAuthMode.LOCAL_GUEST,
    val preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val fatherName: String? = null,
    val employmentStatus: String? = null,
    val photoDataUrl: String? = null
)

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    val preferencesFlow: Flow<UserPreferences> = context.lokMitraDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
                digiLockerOnboardingCompleted = prefs[KEY_DIGILOCKER_ONBOARDING_COMPLETED] ?: false,
                hasCompletedAppTour = prefs[KEY_APP_TOUR_COMPLETED] ?: false,
                preferredLanguage = AppLanguage.fromCode(prefs[KEY_PREFERRED_LANGUAGE]),
                themePreference = ThemePreference.entries.firstOrNull {
                    it.name == prefs[KEY_THEME_PREFERENCE]
                } ?: ThemePreference.SYSTEM,
                voiceConsentAccepted = prefs[KEY_VOICE_CONSENT] ?: false,
                documentConsentAccepted = prefs[KEY_DOCUMENT_CONSENT] ?: false,
                notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
                applicationAlertsEnabled = prefs[KEY_APP_ALERTS_ENABLED] ?: true,
                documentRemindersEnabled = prefs[KEY_DOC_REMINDERS_ENABLED] ?: true,
                schemeRecommendationsEnabled = prefs[KEY_SCHEME_ALERTS_ENABLED] ?: true
            )
        }

    val storedProfileFlow: Flow<StoredCitizenProfileData> = context.lokMitraDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            StoredCitizenProfileData(
                displayName = prefs[KEY_PROFILE_NAME],
                state = prefs[KEY_PROFILE_STATE],
                district = prefs[KEY_PROFILE_DISTRICT],
                email = prefs[KEY_PROFILE_EMAIL],
                authMode = CitizenAuthMode.entries.firstOrNull {
                    it.name == prefs[KEY_AUTH_MODE]
                } ?: CitizenAuthMode.LOCAL_GUEST,
                preferredLanguage = AppLanguage.fromCode(prefs[KEY_PREFERRED_LANGUAGE]),
                dateOfBirth = prefs[KEY_PROFILE_DOB],
                gender = prefs[KEY_PROFILE_GENDER],
                fatherName = prefs[KEY_PROFILE_FATHER_NAME],
                employmentStatus = prefs[KEY_PROFILE_EMPLOYMENT_STATUS],
                photoDataUrl = prefs[KEY_PROFILE_PHOTO]
            )
        }

    suspend fun setPreferredLanguage(language: AppLanguage) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_LANGUAGE] = language.code
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_THEME_PREFERENCE] = theme.name
        }
    }

    suspend fun setDigiLockerOnboardingCompleted(completed: Boolean) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_DIGILOCKER_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setAppTourCompleted(completed: Boolean) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_APP_TOUR_COMPLETED] = completed
        }
    }

    suspend fun completeOnboarding(
        language: AppLanguage,
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = true
            prefs[KEY_PREFERRED_LANGUAGE] = language.code
            prefs[KEY_VOICE_CONSENT] = voiceConsentAccepted
            prefs[KEY_DOCUMENT_CONSENT] = documentConsentAccepted
        }
    }

    suspend fun setConsentSettings(
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_VOICE_CONSENT] = voiceConsentAccepted
            prefs[KEY_DOCUMENT_CONSENT] = documentConsentAccepted
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setNotificationPreferences(
        applicationAlerts: Boolean,
        documentReminders: Boolean,
        schemeRecommendations: Boolean
    ) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_APP_ALERTS_ENABLED] = applicationAlerts
            prefs[KEY_DOC_REMINDERS_ENABLED] = documentReminders
            prefs[KEY_SCHEME_ALERTS_ENABLED] = schemeRecommendations
            prefs[KEY_NOTIFICATIONS_ENABLED] =
                applicationAlerts || documentReminders || schemeRecommendations
        }
    }

    suspend fun saveProfile(
        displayName: String,
        state: String,
        district: String,
        email: String?,
        authMode: CitizenAuthMode? = null,
        dateOfBirth: String? = null,
        gender: String? = null,
        fatherName: String? = null,
        employmentStatus: String? = null,
        photoDataUrl: String? = null,
        updateExtendedFields: Boolean = false
    ) {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_PROFILE_NAME] = displayName.trim()
            prefs[KEY_PROFILE_STATE] = state.trim()
            prefs[KEY_PROFILE_DISTRICT] = district.trim()
            if (email.isNullOrBlank()) {
                prefs.remove(KEY_PROFILE_EMAIL)
            } else {
                prefs[KEY_PROFILE_EMAIL] = email.trim()
            }
            if (authMode != null) {
                prefs[KEY_AUTH_MODE] = authMode.name
            }
            if (updateExtendedFields) {
                if (dateOfBirth.isNullOrBlank()) prefs.remove(KEY_PROFILE_DOB) else prefs[KEY_PROFILE_DOB] = dateOfBirth.trim()
                if (gender.isNullOrBlank()) prefs.remove(KEY_PROFILE_GENDER) else prefs[KEY_PROFILE_GENDER] = gender.trim()
                if (fatherName.isNullOrBlank()) prefs.remove(KEY_PROFILE_FATHER_NAME) else prefs[KEY_PROFILE_FATHER_NAME] = fatherName.trim()
                if (employmentStatus.isNullOrBlank()) prefs.remove(KEY_PROFILE_EMPLOYMENT_STATUS) else prefs[KEY_PROFILE_EMPLOYMENT_STATUS] = employmentStatus.trim()
            } else {
                if (!dateOfBirth.isNullOrBlank()) prefs[KEY_PROFILE_DOB] = dateOfBirth.trim()
                if (!gender.isNullOrBlank()) prefs[KEY_PROFILE_GENDER] = gender.trim()
                if (!fatherName.isNullOrBlank()) prefs[KEY_PROFILE_FATHER_NAME] = fatherName.trim()
                if (!employmentStatus.isNullOrBlank()) prefs[KEY_PROFILE_EMPLOYMENT_STATUS] = employmentStatus.trim()
            }
            if (!photoDataUrl.isNullOrBlank()) {
                prefs[KEY_PROFILE_PHOTO] = photoDataUrl
            }
        }
    }

    suspend fun clearProfile() {
        context.lokMitraDataStore.edit { prefs ->
            prefs.remove(KEY_PROFILE_NAME)
            prefs.remove(KEY_PROFILE_STATE)
            prefs.remove(KEY_PROFILE_DISTRICT)
            prefs.remove(KEY_PROFILE_EMAIL)
            prefs.remove(KEY_AUTH_MODE)
            prefs.remove(KEY_PROFILE_DOB)
            prefs.remove(KEY_PROFILE_GENDER)
            prefs.remove(KEY_PROFILE_FATHER_NAME)
            prefs.remove(KEY_PROFILE_EMPLOYMENT_STATUS)
            prefs.remove(KEY_PROFILE_PHOTO)
        }
    }

    suspend fun resetSessionPreferences() {
        context.lokMitraDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = false
            prefs[KEY_DIGILOCKER_ONBOARDING_COMPLETED] = false
            prefs[KEY_VOICE_CONSENT] = false
            prefs[KEY_DOCUMENT_CONSENT] = false
            prefs.remove(KEY_AUTH_MODE)
        }
    }

    private companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_DIGILOCKER_ONBOARDING_COMPLETED = booleanPreferencesKey("digilocker_onboarding_completed")
        val KEY_APP_TOUR_COMPLETED = booleanPreferencesKey("app_tour_completed")
        val KEY_PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val KEY_THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val KEY_VOICE_CONSENT = booleanPreferencesKey("voice_consent_accepted")
        val KEY_DOCUMENT_CONSENT = booleanPreferencesKey("document_consent_accepted")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_APP_ALERTS_ENABLED = booleanPreferencesKey("application_alerts_enabled")
        val KEY_DOC_REMINDERS_ENABLED = booleanPreferencesKey("document_reminders_enabled")
        val KEY_SCHEME_ALERTS_ENABLED = booleanPreferencesKey("scheme_alerts_enabled")

        val KEY_PROFILE_NAME = stringPreferencesKey("citizen_profile_name")
        val KEY_PROFILE_STATE = stringPreferencesKey("citizen_profile_state")
        val KEY_PROFILE_DISTRICT = stringPreferencesKey("citizen_profile_district")
        val KEY_PROFILE_EMAIL = stringPreferencesKey("citizen_profile_email")
        val KEY_PROFILE_DOB = stringPreferencesKey("citizen_profile_dob")
        val KEY_PROFILE_GENDER = stringPreferencesKey("citizen_profile_gender")
        val KEY_PROFILE_FATHER_NAME = stringPreferencesKey("citizen_profile_father_name")
        val KEY_PROFILE_EMPLOYMENT_STATUS = stringPreferencesKey("citizen_profile_employment_status")
        val KEY_PROFILE_PHOTO = stringPreferencesKey("citizen_profile_photo")
        val KEY_AUTH_MODE = stringPreferencesKey("citizen_auth_mode")
    }
}
