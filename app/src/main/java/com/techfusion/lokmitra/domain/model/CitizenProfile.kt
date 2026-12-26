package com.techfusion.lokmitra.domain.model

import com.techfusion.lokmitra.core.common.AppLanguage

enum class CitizenAuthMode {
    LOCAL_GUEST,
    LINKED_ACCOUNT,
    FIREBASE_AUTHENTICATED
}

data class CitizenProfile(
    val citizenId: String,
    val displayName: String,
    val state: String,
    val district: String,
    val preferredLanguage: AppLanguage,
    val email: String? = null,
    val authMode: CitizenAuthMode = CitizenAuthMode.LOCAL_GUEST
)
