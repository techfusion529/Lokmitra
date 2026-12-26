package com.techfusion.lokmitra.domain.usecase

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.HomeDashboardData
import com.techfusion.lokmitra.domain.repository.DashboardRepository
import javax.inject.Inject

class GetHomeDashboardUseCase @Inject constructor(
    private val dashboardRepository: DashboardRepository
) {
    suspend operator fun invoke(language: AppLanguage): Result<HomeDashboardData> =
        dashboardRepository.getHomeDashboard(language)
}
