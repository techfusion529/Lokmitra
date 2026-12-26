package com.techfusion.lokmitra.feature.discovery

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.data.mock.IndiaSchemesCatalog
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCatalogResult
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.model.SchemeDetail
import com.techfusion.lokmitra.domain.repository.SchemesRepository
import com.techfusion.lokmitra.testutil.FakeProfileRepository
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun filtersSchemesByJurisdictionAndLocation() = runTest {
        val fakeRepo = object : SchemesRepository {
            override suspend fun fetchSchemesForLocation(
                state: String,
                district: String,
                language: AppLanguage,
                query: String?,
                jurisdiction: JurisdictionType?,
                category: SchemeCategory?
            ): Result<SchemeCatalogResult> {
                val list = IndiaSchemesCatalog.getSchemesForLocation(state, district, language, query, jurisdiction, category)
                return Result.success(
                    SchemeCatalogResult(
                        selectedState = state,
                        selectedDistrict = district,
                        schemes = list,
                        centralCount = list.count { it.jurisdiction == JurisdictionType.CENTRAL },
                        stateCount = list.count { it.jurisdiction == JurisdictionType.STATE },
                        dataSource = SchemeDataSource.CURATED_OFFLINE_FALLBACK,
                        syncedAtLabel = "10:00 AM"
                    )
                )
            }

            override suspend fun getSchemeDetail(
                schemeId: String,
                state: String,
                district: String,
                language: AppLanguage
            ): Result<SchemeDetail> = Result.success(
                IndiaSchemesCatalog.getSchemeDetail(schemeId, state, district, language)!!
            )
        }
        val vm = DiscoverViewModel(fakeRepo, FakeProfileRepository(), FakeUserPreferencesRepository())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.catalogState is UiState.Success)
        vm.selectJurisdiction(JurisdictionType.CENTRAL)
        advanceUntilIdle()
        val data = (vm.uiState.value.catalogState as UiState.Success).data
        assertTrue(data.schemes.all { it.jurisdiction == JurisdictionType.CENTRAL })
        assertEquals(JurisdictionType.CENTRAL, vm.uiState.value.selectedJurisdiction)
    }
}
