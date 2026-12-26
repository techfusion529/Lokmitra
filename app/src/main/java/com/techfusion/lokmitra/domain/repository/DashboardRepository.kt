package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.HomeDashboardData

interface DashboardRepository {
    suspend fun getHomeDashboard(language: AppLanguage): Result<HomeDashboardData>
}
