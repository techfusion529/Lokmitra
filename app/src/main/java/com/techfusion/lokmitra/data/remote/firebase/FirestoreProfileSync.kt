package com.techfusion.lokmitra.data.remote.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.DispatcherProvider
import com.techfusion.lokmitra.domain.model.CitizenAuthMode
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.domain.model.UserPreferences
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class CloudProfileBundle(
    val profile: CitizenProfile,
    val themePreference: ThemePreference,
    val preferredLanguage: AppLanguage,
    val voiceConsentAccepted: Boolean,
    val documentConsentAccepted: Boolean,
    val applicationAlertsEnabled: Boolean,
    val documentRemindersEnabled: Boolean,
    val schemeRecommendationsEnabled: Boolean
)

/**
 * Syncs citizen profile and non-sensitive settings to Cloud Firestore (`users/{uid}`)
 * matching the strict schema validation in `firestore.rules`.
 */
@Singleton
class FirestoreProfileSync @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val dispatchers: DispatcherProvider
) : FirebaseProfileSyncContract {

    override val isFirebaseConfigured: Boolean = true

    override suspend fun syncProfileToCloud(
        profile: CitizenProfile,
        preferences: UserPreferences
    ): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val uid = firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid
                ?: return@runCatching Unit
            if (profile.displayName.isBlank() || profile.state.isBlank() || profile.district.isBlank()) {
                return@runCatching Unit
            }
            val docRef = firestore.collection(COLLECTION_USERS).document(uid)
            val snapshot = docRef.get().await()

            val baseFields = mutableMapOf<String, Any>(
                "displayName" to profile.displayName.trim().take(80),
                "state" to profile.state.trim().take(60),
                "district" to profile.district.trim().take(60),
                "preferredLanguage" to preferences.preferredLanguage.code,
                "themePreference" to preferences.themePreference.name,
                "voiceConsentAccepted" to preferences.voiceConsentAccepted,
                "documentConsentAccepted" to preferences.documentConsentAccepted,
                "applicationAlertsEnabled" to preferences.applicationAlertsEnabled,
                "documentRemindersEnabled" to preferences.documentRemindersEnabled,
                "schemeRecommendationsEnabled" to preferences.schemeRecommendationsEnabled,
                "authMode" to profile.authMode.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            profile.email?.trim()?.takeIf { it.contains("@") && it.length <= 160 }?.let { validEmail ->
                baseFields["email"] = validEmail
            }

            if (!snapshot.exists()) {
                baseFields["uid"] = uid
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseFields).await()
            } else {
                // Keep immutable uid & createdAt intact per firestore.rules
                docRef.update(baseFields).await()
            }
            Unit
        }
    }

    override suspend fun fetchProfileFromCloud(uid: String): Result<CitizenProfile?> =
        withContext(dispatchers.io) {
            fetchCloudBundle(uid).map { it?.profile }
        }

    suspend fun fetchCloudBundle(uid: String): Result<CloudProfileBundle?> =
        withContext(dispatchers.io) {
            runCatching {
                val doc = firestore.collection(COLLECTION_USERS).document(uid).get().await()
                if (!doc.exists()) return@runCatching null

                val language = AppLanguage.fromCode(doc.getString("preferredLanguage"))
                val theme = ThemePreference.entries.firstOrNull {
                    it.name == doc.getString("themePreference")
                } ?: ThemePreference.SYSTEM
                val authMode = CitizenAuthMode.entries.firstOrNull {
                    it.name == doc.getString("authMode")
                } ?: CitizenAuthMode.FIREBASE_AUTHENTICATED

                val profile = CitizenProfile(
                    citizenId = uid,
                    displayName = doc.getString("displayName").orEmpty(),
                    state = doc.getString("state").orEmpty(),
                    district = doc.getString("district").orEmpty(),
                    preferredLanguage = language,
                    email = doc.getString("email"),
                    authMode = authMode
                )
                CloudProfileBundle(
                    profile = profile,
                    themePreference = theme,
                    preferredLanguage = language,
                    voiceConsentAccepted = doc.getBoolean("voiceConsentAccepted") ?: false,
                    documentConsentAccepted = doc.getBoolean("documentConsentAccepted") ?: false,
                    applicationAlertsEnabled = doc.getBoolean("applicationAlertsEnabled") ?: true,
                    documentRemindersEnabled = doc.getBoolean("documentRemindersEnabled") ?: true,
                    schemeRecommendationsEnabled = doc.getBoolean("schemeRecommendationsEnabled") ?: true
                )
            }
        }

    private companion object {
        const val COLLECTION_USERS = "users"
    }
}
