package com.techfusion.lokmitra.feature.profile

import com.techfusion.lokmitra.domain.model.ThemePreference
import com.techfusion.lokmitra.testutil.FakeAuthRepository
import com.techfusion.lokmitra.testutil.FakeFirebaseSync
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
class ProfileViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun updateProfileAndThemeAndSignOutWorkCleanly() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val auth = FakeAuthRepository(activeSession = true)
        val profile = FakeProfileRepository()
        val vm = ProfileViewModel(auth, profile, prefs, FakeFirebaseSync(true))
        advanceUntilIdle()

        vm.selectTheme(ThemePreference.DARK)
        vm.saveProfile(
            displayName = "Aarav Sharma",
            state = "Tamil Nadu",
            district = "Chennai",
            email = "aarav@example.com",
            dateOfBirth = "15-08-2003",
            gender = "Male",
            fatherName = "Rajesh Sharma",
            employmentStatus = "student",
            updateExtendedFields = true
        )
        advanceUntilIdle()

        assertEquals(ThemePreference.DARK, vm.uiState.value.preferences.themePreference)
        assertEquals("Aarav Sharma", vm.uiState.value.profile?.displayName)
        assertEquals("Tamil Nadu", vm.uiState.value.profile?.state)
        assertEquals("15-08-2003", vm.uiState.value.profile?.dateOfBirth)
        assertEquals("Male", vm.uiState.value.profile?.gender)
        assertEquals("Rajesh Sharma", vm.uiState.value.profile?.fatherName)
        assertEquals("student", vm.uiState.value.profile?.employmentStatus)

        vm.signOut()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSignedOut)
    }
}
