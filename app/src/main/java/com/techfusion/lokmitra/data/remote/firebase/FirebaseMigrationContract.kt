package com.techfusion.lokmitra.data.remote.firebase

import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.UserPreferences

/**
 * Contract defining how LokMitra's local Citizen Profile & Preferences sync with
 * Firebase Authentication and Cloud Firestore (`users/{uid}`) once a Firebase project
 * is linked (`app/google-services.json` + Firebase BOM dependencies).
 *
 * Security & Privacy Rules:
 * - Never store Aadhaar numbers, OTPs, or government portal passwords in Firestore.
 * - Firestore security rules must restrict read/write on `users/{uid}` strictly to `request.auth.uid == uid`.
 */
interface FirebaseProfileSyncContract {
    val isFirebaseConfigured: Boolean
    suspend fun syncProfileToCloud(profile: CitizenProfile, preferences: UserPreferences): Result<Unit>
    suspend fun fetchProfileFromCloud(uid: String): Result<CitizenProfile?>
}

class UnconfiguredFirebaseProfileSync : FirebaseProfileSyncContract {
    override val isFirebaseConfigured: Boolean = false

    override suspend fun syncProfileToCloud(
        profile: CitizenProfile,
        preferences: UserPreferences
    ): Result<Unit> = Result.success(Unit)

    override suspend fun fetchProfileFromCloud(uid: String): Result<CitizenProfile?> =
        Result.success(null)
}
