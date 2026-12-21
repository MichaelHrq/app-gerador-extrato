package com.michaelhrq.geradorextrato.frontend

import com.michaelhrq.geradorextrato.ui.InMemoryCompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.screens.profile.LogoStore
import com.michaelhrq.geradorextrato.ui.screens.profile.ProfileViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val fakeLogoStore = object : LogoStore {
        override suspend fun importLogo(sourceUri: String): String = "/internal/company_logo/logo.png"
    }

    @Test
    fun save_withMissingRequiredFields_exposesFieldErrorsIncludingCity() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val vm = ProfileViewModel(repo, fakeLogoStore)
        advanceUntilIdle()

        vm.save()

        val state = vm.state.value
        assertFalse(state.saved)
        assertTrue("companyName" in state.errors)
        assertTrue("city" in state.errors)
        assertTrue("pixKey" in state.errors)
        assertNull(repo.getProfile())
    }

    @Test
    fun save_withValidFieldsAndOptionalLogo_persistsProfile() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val vm = ProfileViewModel(repo, fakeLogoStore)
        advanceUntilIdle()

        vm.onFieldChange("companyName", "Silvestre Climatização")
        vm.onFieldChange("cnpj", "68.989.057/0001-07")
        vm.onFieldChange("address", "Rua A, 123")
        vm.onFieldChange("city", "Manaus")
        vm.onFieldChange("cep", "69050-010")
        vm.onFieldChange("agency", "0001")
        vm.onFieldChange("checkingAccount", "12345-6")
        vm.onFieldChange("bankName", "Nubank")
        vm.onFieldChange("pixKey", "contato@empresa.com")
        vm.onFieldChange("phone", "(92) 99160-2490")
        vm.onLogoPicked("content://picker/logo.png")
        advanceUntilIdle()

        assertEquals("/internal/company_logo/logo.png", vm.state.value.form.logoPath)

        vm.removeLogo()
        assertNull(vm.state.value.form.logoPath)

        vm.save()
        advanceUntilIdle()

        assertTrue(vm.state.value.saved)
        val persisted = repo.getProfile()
        assertEquals("Manaus", persisted?.city)
        assertNull(persisted?.logoPath)
    }
}
