package com.techfusion.lokmitra.feature.applications

import com.techfusion.lokmitra.core.network.LokMitraApiService
import com.techfusion.lokmitra.data.remote.dto.ApplicationReadinessSummaryDto
import com.techfusion.lokmitra.data.remote.dto.BenefitApplicationDto
import com.techfusion.lokmitra.data.remote.dto.UpdateApplicationRequestDto
import com.techfusion.lokmitra.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class ApplicationsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun fakeApi(): LokMitraApiService {
        val store = mutableListOf<BenefitApplicationDto>()
        return Proxy.newProxyInstance(
            LokMitraApiService::class.java.classLoader,
            arrayOf(LokMitraApiService::class.java)
        ) { _, method, args ->
            when (method.name) {
                "listApplications" -> store.toList()
                "startOrResumeApplication" -> {
                    val existing = store.firstOrNull { it.schemeId == "pm-kisan" }
                    if (existing != null) {
                        existing.copy(resumed = true)
                    } else {
                        val created = BenefitApplicationDto(
                            id = "app-1",
                            schemeId = "pm-kisan",
                            schemeName = "PM-KISAN Samman Nidhi",
                            status = "draft",
                            resumed = false,
                            readiness = ApplicationReadinessSummaryDto(requiredDocuments = 2, verifiedDocuments = 1)
                        )
                        store.add(created)
                        created
                    }
                }
                "updateApplication" -> {
                    val id = args[0] as String
                    val req = args[1] as UpdateApplicationRequestDto
                    val idx = store.indexOfFirst { it.id == id }
                    val updated = store[idx].copy(
                        status = req.status ?: store[idx].status,
                        referenceNumber = if (req.status == "submitted") "LM-20261229-ABC123" else store[idx].referenceNumber
                    )
                    store[idx] = updated
                    updated
                }
                "deleteApplication" -> {
                    val id = args[0] as String
                    store.removeAll { it.id == id }
                    Unit
                }
                else -> error("Unexpected call: ${method.name}")
            }
        } as LokMitraApiService
    }

    @Test
    fun startResumeSubmitWithdrawAndDeleteApplication() = runTest {
        val vm = ApplicationsViewModel(fakeApi())
        vm.loadApplications("en")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.applications.isEmpty())

        vm.startOrResume("pm-kisan")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.applications.size)
        assertEquals("started", vm.uiState.value.statusMessage)

        vm.startOrResume("pm-kisan")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.applications.size)
        assertEquals("resumed", vm.uiState.value.statusMessage)

        vm.markSubmitted("app-1")
        advanceUntilIdle()
        assertEquals("submitted", vm.uiState.value.applications.first().status)
        assertEquals("LM-20261229-ABC123", vm.uiState.value.applications.first().referenceNumber)

        vm.withdraw("app-1")
        advanceUntilIdle()
        assertEquals("withdrawn", vm.uiState.value.applications.first().status)

        vm.deleteDraft("app-1")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.applications.isEmpty())
    }
}
