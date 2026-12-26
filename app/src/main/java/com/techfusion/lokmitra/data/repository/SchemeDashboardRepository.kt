package com.techfusion.lokmitra.data.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.HomeDashboardData
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.repository.DashboardRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.SchemesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SchemeDashboardRepository @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val schemesRepository: SchemesRepository
) : DashboardRepository {

    override suspend fun getHomeDashboard(language: AppLanguage): Result<HomeDashboardData> {
        val profile = profileRepository.observeProfile(language).first()
        val catalog = schemesRepository.fetchSchemesForLocation(
            state = profile.state,
            district = profile.district,
            language = language
        ).getOrNull()

        val schemes = catalog?.schemes.orEmpty()
        return Result.success(
            HomeDashboardData(
                citizen = profile,
                pendingActions = emptyList(),
                discoverSchemes = schemes,
                recommendedSchemes = schemes.take(4),
                activeApplications = emptyList(),
                recentActivity = emptyList(),
                digiLockerConnected = false,
                issuedDocsCount = 0,
                dataSource = catalog?.dataSource ?: SchemeDataSource.CURATED_OFFLINE_FALLBACK
            )
        )
    }
}
