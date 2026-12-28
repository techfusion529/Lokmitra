package com.techfusion.lokmitra.domain.model

import com.techfusion.lokmitra.core.common.AppLanguage
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter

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
    val authMode: CitizenAuthMode = CitizenAuthMode.LOCAL_GUEST,
    val dateOfBirth: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val fatherName: String? = null,
    val employmentStatus: String? = null,
    val photoDataUrl: String? = null
) {
    val computedAge: Int?
        get() = age ?: computeAgeFromDob(dateOfBirth)
}

fun computeAgeFromDob(dob: String?): Int? {
    val text = dob?.trim().orEmpty()
    if (text.length < 8) return null
    val formats = listOf("dd-MM-yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "yyyy/MM/dd")
    val parsed = formats.firstNotNullOfOrNull { pattern ->
        runCatching { LocalDate.parse(text.take(10), DateTimeFormatter.ofPattern(pattern)) }.getOrNull()
    } ?: return null
    val years = Period.between(parsed, LocalDate.now()).years
    return years.takeIf { it in 0..130 }
}
