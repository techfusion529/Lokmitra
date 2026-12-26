package com.techfusion.lokmitra.feature.home

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.HomeDashboardData
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.repository.DashboardRepository
import com.techfusion.lokmitra.domain.usecase.GetHomeDashboardUseCase
import com.techfusion.lokmitra.testutil.FakeUserPreferencesRepository
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun loadsDashboardAndTogglesBookmarks() = runTest {
        val repo = object : DashboardRepository {
            override suspend fun getHomeDashboard(language: AppLanguage): Result<HomeDashboardData> =
                Result.success(
                    HomeDashboardData(
                        citizen = CitizenProfile("u1", "Priya", "West Bengal", "Kolkata", language),
                        pendingActions = emptyList(),
                        discoverSchemes = emptyList(),
                        recommendedSchemes = emptyList(),
                        activeApplications = emptyList(),
                        recentActivity = emptyList()
                    )
                )
        }
        val vm = HomeViewModel(GetHomeDashboardUseCase(repo), FakeUserPreferencesRepository())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.dashboardState is UiState.Success)
        vm.toggleBookmark("pm-kisan")
        assertTrue("pm-kisan" in vm.uiState.value.bookmarkedSchemeIds)
        vm.selectCategory(SchemeCategory.AGRICULTURE)
        assertTrue(vm.uiState.value.selectedCategory == SchemeCategory.AGRICULTURE)
    }
}
