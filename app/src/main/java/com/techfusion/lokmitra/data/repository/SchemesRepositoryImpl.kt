package com.techfusion.lokmitra.data.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.DispatcherProvider
import com.techfusion.lokmitra.core.common.IndiaLocations
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.mock.IndiaSchemesCatalog
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCatalogResult
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.model.SchemeDetail
import com.techfusion.lokmitra.domain.model.SchemeSummary
import com.techfusion.lokmitra.domain.repository.SchemesRepository
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SchemesRepositoryImpl @Inject constructor(
    private val apiService: LokMitraApiService,
    private val apiConfig: ApiConfig,
    private val dispatchers: DispatcherProvider
) : SchemesRepository {

    private val timeFmt = DateTimeFormatter.ofPattern("hh:mm a")

    override suspend fun fetchSchemesForLocation(
        state: String,
        district: String,
        language: AppLanguage,
        query: String?,
        jurisdiction: JurisdictionType?,
        category: SchemeCategory?
    ): Result<SchemeCatalogResult> = withContext(dispatchers.io) {
        val normState = IndiaLocations.normalizeState(state)
        val normDistrict = IndiaLocations.normalizeDistrict(district, normState)
        val q = query?.trim().orEmpty()

        val remote = if (!apiConfig.useMockBackend) {
            runCatching {
                apiService.getSchemes(
                    state = normState,
                    district = normDistrict,
                    language = language.code
                ).map { dto ->
                    SchemeSummary(
                        id = dto.schemeId,
                        name = dto.name,
                        department = dto.department,
                        jurisdiction = if (dto.jurisdiction.equals("STATE", true)) JurisdictionType.STATE else JurisdictionType.CENTRAL,
                        stateName = dto.stateName,
                        districtScope = dto.districtScope,
                        category = parseCategory(dto.category),
                        benefitSummary = dto.benefitSummary,
                        eligibilitySummary = dto.eligibilitySummary,
                        requiredDocuments = dto.requiredDocuments,
                        officialPortalUrl = dto.applicationUrl,
                        lastVerifiedDate = dto.lastVerifiedDate
                    )
                }
            }.getOrNull()
        } else null

        val source = if (!remote.isNullOrEmpty()) SchemeDataSource.FASTAPI_BACKEND else SchemeDataSource.CURATED_OFFLINE_FALLBACK
        val rawList = if (!remote.isNullOrEmpty()) {
            remote
        } else {
            IndiaSchemesCatalog.getSchemesForLocation(normState, normDistrict, language)
        }

        val byCategoryAndQuery = rawList.filter { s ->
            (category == null || s.category == category) &&
                (q.isEmpty() || s.name.contains(q, true) || s.department.contains(q, true) || s.benefitSummary.contains(q, true))
        }
        val filtered = byCategoryAndQuery.filter { s ->
            jurisdiction == null || s.jurisdiction == jurisdiction
        }

        Result.success(
            SchemeCatalogResult(
                selectedState = normState,
                selectedDistrict = normDistrict,
                schemes = filtered,
                centralCount = byCategoryAndQuery.count { it.jurisdiction == JurisdictionType.CENTRAL },
                stateCount = byCategoryAndQuery.count { it.jurisdiction == JurisdictionType.STATE },
                dataSource = source,
                syncedAtLabel = LocalTime.now().format(timeFmt)
            )
        )
    }

    override suspend fun getSchemeDetail(
        schemeId: String,
        state: String,
        district: String,
        language: AppLanguage
    ): Result<SchemeDetail> = withContext(dispatchers.io) {
        val normState = IndiaLocations.normalizeState(state)
        val normDistrict = IndiaLocations.normalizeDistrict(district, normState)

        val remote = if (!apiConfig.useMockBackend) {
            runCatching {
                val dto = apiService.getSchemeDetail(
                    schemeId = schemeId,
                    district = normDistrict,
                    language = language.code
                )
                SchemeDetail(
                    id = dto.schemeId,
                    name = dto.name,
                    department = dto.department.orEmpty(),
                    jurisdiction = if (dto.jurisdiction.equals("STATE", true)) JurisdictionType.STATE else JurisdictionType.CENTRAL,
                    stateName = dto.stateName,
                    districtName = dto.districtName ?: normDistrict,
                    category = parseCategory(dto.category),
                    description = dto.description,
                    benefits = dto.benefits,
                    eligibilityConditions = dto.eligibilityConditions,
                    requiredDocuments = dto.requiredDocuments,
                    applicationProcedure = dto.applicationProcedure,
                    officialSourceUrl = dto.officialSourceUrl,
                    lastVerifiedDate = dto.lastVerifiedDate,
                    freshnessStatus = dto.freshnessStatus
                )
            }.getOrNull()
        } else null

        val resolved = remote ?: IndiaSchemesCatalog.getSchemeDetail(schemeId, normState, normDistrict, language)
        if (resolved != null) {
            Result.success(resolved)
        } else {
            Result.failure(NoSuchElementException("Scheme not found: $schemeId"))
        }
    }

    private fun parseCategory(raw: String): SchemeCategory =
        runCatching { SchemeCategory.valueOf(raw.trim().uppercase()) }
            .getOrDefault(SchemeCategory.SOCIAL_SECURITY)
}
