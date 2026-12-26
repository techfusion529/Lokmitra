package com.techfusion.lokmitra.domain.usecase

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import javax.inject.Inject

class CompleteOnboardingUseCase @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(
        language: AppLanguage,
        voiceConsentAccepted: Boolean,
        documentConsentAccepted: Boolean
    ): Result<Unit> {
        if (!authRepository.hasActiveSession()) {
            return Result.failure(
                IllegalStateException("Please sign in with Google before completing onboarding.")
            )
        }
        preferencesRepository.completeOnboarding(
            language = language,
            voiceConsentAccepted = voiceConsentAccepted,
            documentConsentAccepted = documentConsentAccepted
        )
        return Result.success(Unit)
    }
}
