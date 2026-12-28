package com.techfusion.lokmitra.testutil

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.permissions.PermissionChecker
import com.techfusion.lokmitra.data.remote.firebase.FirebaseProfileSyncContract
import com.techfusion.lokmitra.domain.model.CitizenAuthMode
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeUserPreferencesRepository(
    initial: UserPreferences = UserPreferences()
) : UserPreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: Flow<UserPreferences> = state.asStateFlow()

    override suspend fun setPreferredLanguage(language: AppLanguage) {
        state.update { it.copy(preferredLanguage = language) }
    }

    override suspend fun setThemePreference(theme: ThemePreference) {
        state.update { it.copy(themePreference = theme) }
    }

    override suspend fun setDigiLockerOnboardingCompleted(completed: Boolean) {
        state.update { it.copy(digiLockerOnboardingCompleted = completed) }
    }

    override suspend fun setAppTourCompleted(completed: Boolean) {
        state.update { it.copy(hasCompletedAppTour = completed) }
    }

    override suspend fun completeOnboarding(
        language: AppLanguage,
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ) {
        state.update {
            it.copy(
                preferredLanguage = language,
                onboardingCompleted = true,
                voiceConsentAccepted = voiceConsentAccepted,
                documentConsentAccepted = documentConsentAccepted
            )
        }
    }

    override suspend fun setConsentSettings(voiceConsentAccepted: Boolean, documentConsentAccepted: Boolean) {
        state.update {
            it.copy(voiceConsentAccepted = voiceConsentAccepted, documentConsentAccepted = documentConsentAccepted)
        }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        state.update { it.copy(notificationsEnabled = enabled) }
    }

    override suspend fun setNotificationPreferences(
        applicationAlerts: Boolean,
        documentReminders: Boolean,
        schemeRecommendations: Boolean
    ) {
        state.update {
            it.copy(
                applicationAlertsEnabled = applicationAlerts,
                documentRemindersEnabled = documentReminders,
                schemeRecommendationsEnabled = schemeRecommendations
            )
        }
    }

    override suspend fun resetSessionPreferences() {
        state.update {
            it.copy(onboardingCompleted = false, digiLockerOnboardingCompleted = false)
        }
    }
}

class FakeAuthRepository(
    private var activeSession: Boolean = false,
    private var profile: CitizenProfile = CitizenProfile(
        citizenId = "uid-1",
        displayName = "Test Citizen",
        state = "Puducherry",
        district = "Puducherry",
        preferredLanguage = AppLanguage.ENGLISH,
        email = "citizen@example.com",
        authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
    )
) : AuthRepository {
    override suspend fun hasActiveSession(): Boolean = activeSession
    override suspend fun currentUid(): String? = if (activeSession) profile.citizenId else null
    override suspend fun startCitizenSession(preferredLanguage: AppLanguage): Result<CitizenProfile> {
        activeSession = true
        return Result.success(profile)
    }
    override suspend fun signInWithEmail(email: String, password: String, language: AppLanguage): Result<CitizenProfile> {
        activeSession = true
        return Result.success(profile.copy(email = email))
    }
    override suspend fun signUpWithEmail(displayName: String, email: String, password: String, language: AppLanguage): Result<CitizenProfile> {
        activeSession = true
        profile = profile.copy(displayName = displayName, email = email)
        return Result.success(profile)
    }
    override suspend fun signInWithGoogleIdToken(idToken: String, language: AppLanguage): Result<CitizenProfile> {
        activeSession = true
        return Result.success(profile)
    }
    override suspend fun getCurrentCitizen(language: AppLanguage): Result<CitizenProfile> =
        if (activeSession) Result.success(profile) else Result.failure(IllegalStateException("No session"))
    override suspend fun logout() {
        activeSession = false
    }
}

class FakeProfileRepository(
    initial: CitizenProfile = CitizenProfile(
        citizenId = "uid-1",
        displayName = "Test Citizen",
        state = "Puducherry",
        district = "Puducherry",
        preferredLanguage = AppLanguage.ENGLISH,
        email = "citizen@example.com",
        authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
    )
) : ProfileRepository {
    private val state = MutableStateFlow(initial)
    override fun observeProfile(language: AppLanguage): Flow<CitizenProfile> = state.asStateFlow()
    override suspend fun updateProfile(
        displayName: String,
        state: String,
        district: String,
        email: String?,
        dateOfBirth: String?,
        gender: String?,
        fatherName: String?,
        employmentStatus: String?,
        updateExtendedFields: Boolean
    ): Result<CitizenProfile> {
        val updated = this.state.value.copy(
            displayName = displayName,
            state = state,
            district = district,
            email = email,
            dateOfBirth = if (updateExtendedFields) dateOfBirth else (dateOfBirth ?: this.state.value.dateOfBirth),
            gender = if (updateExtendedFields) gender else (gender ?: this.state.value.gender),
            fatherName = if (updateExtendedFields) fatherName else (fatherName ?: this.state.value.fatherName),
            employmentStatus = if (updateExtendedFields) employmentStatus else (employmentStatus ?: this.state.value.employmentStatus)
        )
        this.state.value = updated
        return Result.success(updated)
    }
    override suspend fun signInWithEmail(email: String, password: String): Result<CitizenProfile> = Result.success(state.value)
    override suspend fun signUpWithEmail(displayName: String, email: String, password: String, state: String, district: String): Result<CitizenProfile> = Result.success(this.state.value)
    override suspend fun signInWithGoogle(idToken: String): Result<CitizenProfile> = Result.success(state.value)
    override suspend fun syncPreferencesToCloud() {}
    override suspend fun clearProfile() {}
}

class FakeFirebaseSync(override val isFirebaseConfigured: Boolean = true) : FirebaseProfileSyncContract {
    override suspend fun syncProfileToCloud(profile: CitizenProfile, preferences: UserPreferences): Result<Unit> = Result.success(Unit)
    override suspend fun fetchProfileFromCloud(uid: String): Result<CitizenProfile?> = Result.success(null)
}

class FakePermissionChecker(private val granted: Boolean = false) : PermissionChecker {
    override fun isMicrophoneGranted(): Boolean = granted
}
