package com.techfusion.lokmitra.data.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.DispatcherProvider
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.CitizenProfileUpdateDto
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.local.UserPreferencesDataStore
import com.techfusion.lokmitra.data.remote.firebase.FirebaseProfileSyncContract
import com.techfusion.lokmitra.data.remote.firebase.FirestoreProfileSync
import com.techfusion.lokmitra.domain.model.CitizenAuthMode
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates local DataStore profile persistence with Firebase Authentication and
 * Cloud Firestore (`users/{uid}`) sync — with zero mock/demo citizen fallbacks.
 */
@Singleton
class LocalProfileRepository @Inject constructor(
    private val dataStore: UserPreferencesDataStore,
    private val authRepository: AuthRepository,
    private val firebaseSync: FirebaseProfileSyncContract,
    private val apiService: LokMitraApiService,
    private val apiConfig: ApiConfig,
    private val dispatchers: DispatcherProvider
) : ProfileRepository {

    override fun observeProfile(language: AppLanguage): Flow<CitizenProfile> =
        dataStore.storedProfileFlow.map { stored ->
            val liveAuthProfile = authRepository.getCurrentCitizen(language).getOrNull()
            val storedName = stored.displayName?.trim().orEmpty()
            val isStaleSeedName = storedName.equals(LEGACY_SEED_NAME, ignoreCase = true)
            val resolvedName = when {
                storedName.isNotBlank() && !isStaleSeedName -> storedName
                !liveAuthProfile?.displayName.isNullOrBlank() -> liveAuthProfile.displayName
                else -> ""
            }
            val resolvedEmail = liveAuthProfile?.email?.takeIf { it.isNotBlank() } ?: stored.email
            CitizenProfile(
                citizenId = liveAuthProfile?.citizenId ?: authRepository.currentUid().orEmpty(),
                displayName = resolvedName,
                state = stored.state?.trim().orEmpty(),
                district = stored.district?.trim().orEmpty(),
                preferredLanguage = language,
                email = resolvedEmail,
                authMode = if (liveAuthProfile != null) liveAuthProfile.authMode else stored.authMode,
                dateOfBirth = stored.dateOfBirth,
                gender = stored.gender,
                fatherName = stored.fatherName,
                employmentStatus = stored.employmentStatus,
                photoDataUrl = stored.photoDataUrl
            )
        }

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
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        if (displayName.isBlank() || state.isBlank() || district.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Name, state, and district are required"))
        }
        dataStore.saveProfile(
            displayName = displayName,
            state = state,
            district = district,
            email = email,
            dateOfBirth = dateOfBirth,
            gender = gender,
            fatherName = fatherName,
            employmentStatus = employmentStatus,
            updateExtendedFields = updateExtendedFields
        )
        val prefs = dataStore.preferencesFlow.first()
        val updated = observeProfile(prefs.preferredLanguage).first()
        if (!apiConfig.useMockBackend) {
            runCatching {
                apiService.updateCitizenProfile(
                    CitizenProfileUpdateDto(
                        fullName = updated.displayName.takeIf { it.isNotBlank() },
                        dateOfBirth = updated.dateOfBirth,
                        gender = updated.gender,
                        fatherName = updated.fatherName,
                        domicileState = updated.state.takeIf { it.isNotBlank() },
                        district = updated.district.takeIf { it.isNotBlank() },
                        employmentStatus = updated.employmentStatus.orEmpty()
                    )
                )
            }
        }
        firebaseSync.syncProfileToCloud(updated, prefs)
        Result.success(updated)
    }

    override suspend fun syncProfileFromBackend(): Result<CitizenProfile?> = withContext(dispatchers.io) {
        if (apiConfig.useMockBackend) return@withContext Result.success(null)
        runCatching {
            val remote = apiService.getCitizenProfile()
            val stored = dataStore.storedProfileFlow.first()
            val prefs = dataStore.preferencesFlow.first()
            val mergedName = stored.displayName?.takeIf { it.isNotBlank() } ?: remote.fullName.orEmpty()
            val mergedState = stored.state?.takeIf { it.isNotBlank() } ?: remote.domicileState.orEmpty()
            val mergedDistrict = stored.district?.takeIf { it.isNotBlank() } ?: remote.district.orEmpty()
            val mergedDob = remote.dateOfBirth?.takeIf { it.isNotBlank() } ?: stored.dateOfBirth
            val mergedGender = remote.gender?.takeIf { it.isNotBlank() } ?: stored.gender
            val mergedFather = remote.fatherName?.takeIf { it.isNotBlank() } ?: stored.fatherName
            val mergedEmployment = remote.employmentStatus?.takeIf { it.isNotBlank() } ?: stored.employmentStatus
            val mergedPhoto = remote.photoDataUrl?.takeIf { it.isNotBlank() } ?: stored.photoDataUrl

            dataStore.saveProfile(
                displayName = mergedName,
                state = mergedState,
                district = mergedDistrict,
                email = stored.email,
                dateOfBirth = mergedDob,
                gender = mergedGender,
                fatherName = mergedFather,
                employmentStatus = mergedEmployment,
                photoDataUrl = mergedPhoto
            )
            observeProfile(prefs.preferredLanguage).first().copy(age = remote.age)
        }
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        if (!email.contains("@") || password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid email and password (6+ characters)"))
        }
        val prefs = dataStore.preferencesFlow.first()
        authRepository.signInWithEmail(email, password, prefs.preferredLanguage).fold(
            onSuccess = { authProfile -> restoreOrPersistAuthenticatedProfile(authProfile) },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String,
        state: String,
        district: String
    ): Result<CitizenProfile> = withContext(dispatchers.io) {
        if (displayName.isBlank() || !email.contains("@") || password.length < 6 || state.isBlank() || district.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter valid name, email, password (6+ chars), state, and district")
            )
        }
        val prefs = dataStore.preferencesFlow.first()
        authRepository.signUpWithEmail(
            displayName = displayName,
            email = email,
            password = password,
            language = prefs.preferredLanguage
        ).fold(
            onSuccess = { authProfile ->
                dataStore.saveProfile(
                    displayName = displayName,
                    state = state,
                    district = district,
                    email = authProfile.email ?: email,
                    authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
                )
                val updated = observeProfile(prefs.preferredLanguage).first()
                firebaseSync.syncProfileToCloud(updated, prefs)
                Result.success(updated)
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun signInWithGoogle(idToken: String): Result<CitizenProfile> =
        withContext(dispatchers.io) {
            val prefs = dataStore.preferencesFlow.first()
            authRepository.signInWithGoogleIdToken(idToken, prefs.preferredLanguage).fold(
                onSuccess = { authProfile -> restoreOrPersistAuthenticatedProfile(authProfile) },
                onFailure = { Result.failure(it) }
            )
        }

    override suspend fun syncPreferencesToCloud() {
        withContext(dispatchers.io) {
            val prefs = dataStore.preferencesFlow.first()
            val profile = observeProfile(prefs.preferredLanguage).first()
            if (profile.displayName.isNotBlank() && profile.state.isNotBlank() && profile.district.isNotBlank()) {
                firebaseSync.syncProfileToCloud(profile, prefs)
            }
        }
    }

    override suspend fun clearProfile() = withContext(dispatchers.io) {
        dataStore.clearProfile()
    }

    private suspend fun restoreOrPersistAuthenticatedProfile(authProfile: CitizenProfile): Result<CitizenProfile> {
        val prefs = dataStore.preferencesFlow.first()
        val cloudBundle = if (firebaseSync is FirestoreProfileSync) {
            firebaseSync.fetchCloudBundle(authProfile.citizenId).getOrNull()
        } else null

        if (cloudBundle != null) {
            val cloudName = cloudBundle.profile.displayName.trim()
            val resolvedName = if (cloudName.isNotBlank() && !cloudName.equals(LEGACY_SEED_NAME, ignoreCase = true)) {
                cloudName
            } else {
                authProfile.displayName
            }
            dataStore.saveProfile(
                displayName = resolvedName,
                state = cloudBundle.profile.state,
                district = cloudBundle.profile.district,
                email = authProfile.email ?: cloudBundle.profile.email,
                authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
            )
            dataStore.setPreferredLanguage(cloudBundle.preferredLanguage)
            dataStore.setThemePreference(cloudBundle.themePreference)
            dataStore.setConsentSettings(
                voiceConsentAccepted = cloudBundle.voiceConsentAccepted,
                documentConsentAccepted = cloudBundle.documentConsentAccepted
            )
            dataStore.setNotificationPreferences(
                applicationAlerts = cloudBundle.applicationAlertsEnabled,
                documentReminders = cloudBundle.documentRemindersEnabled,
                schemeRecommendations = cloudBundle.schemeRecommendationsEnabled
            )
            return Result.success(
                cloudBundle.profile.copy(
                    displayName = resolvedName,
                    email = authProfile.email ?: cloudBundle.profile.email
                )
            )
        }

        val currentStored = dataStore.storedProfileFlow.first()
        val storedName = currentStored.displayName?.trim().orEmpty()
        val mergedName = authProfile.displayName.takeIf { it.isNotBlank() }
            ?: storedName.takeIf { it.isNotBlank() && !it.equals(LEGACY_SEED_NAME, ignoreCase = true) }
            ?: ""
        val mergedState = currentStored.state?.trim().orEmpty()
        val mergedDistrict = currentStored.district?.trim().orEmpty()

        dataStore.saveProfile(
            displayName = mergedName,
            state = mergedState,
            district = mergedDistrict,
            email = authProfile.email,
            authMode = CitizenAuthMode.FIREBASE_AUTHENTICATED
        )
        val updated = observeProfile(prefs.preferredLanguage).first()
        // Only write to Firestore once state & district are chosen (satisfies firestore.rules minLen >= 1)
        if (updated.displayName.isNotBlank() && updated.state.isNotBlank() && updated.district.isNotBlank()) {
            firebaseSync.syncProfileToCloud(updated, prefs)
        }
        return Result.success(updated)
    }

    private companion object {
        const val LEGACY_SEED_NAME = "Asha Devi"
    }
}
