package com.michaelhrq.geradorextrato.frontend

import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.ui.InMemoryClientRepository
import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientFormViewModel
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FormattersAndValidatorsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun formatCurrency_formatsBrlProperly() {
        assertEquals("R$ 0,00", Formatters.formatCurrency(0L))
        assertEquals("R$ 150,00", Formatters.formatCurrency(15000L))
        assertEquals("R$ 1.234.567,89", Formatters.formatCurrency(123456789L))
    }

    @Test
    fun parseCurrencyToCents_acceptsValidAndRejectsInvalid() {
        assertEquals(15000L, Formatters.parseCurrencyToCents("150"))
        assertEquals(15050L, Formatters.parseCurrencyToCents("150,5"))
        assertEquals(150000L, Formatters.parseCurrencyToCents("1.500,00"))
        assertEquals(15050L, Formatters.parseCurrencyToCents("150.50"))
        assertNull(Formatters.parseCurrencyToCents(""))
        assertNull(Formatters.parseCurrencyToCents("-10,00"))
        assertNull(Formatters.parseCurrencyToCents("10,123"))
        assertNull(Formatters.parseCurrencyToCents("abc"))
    }

    @Test
    fun formatDate_formatsDdMmYyyy() {
        assertEquals("21/12/2026", Formatters.formatDate(LocalDate.of(2026, 12, 21)))
    }

    @Test
    fun validateProfile_requiresAllFieldsIncludingCity() {
        val errors = FormValidators.validateProfile(
            companyName = "",
            cnpj = "123",
            address = "",
            city = "",
            cep = "69000",
            agency = "",
            checkingAccount = "",
            bankName = "",
            pixKey = "",
            phone = "999"
        )
        assertEquals(
            setOf("companyName", "cnpj", "address", "city", "cep", "agency", "checkingAccount", "bankName", "pixKey", "phone"),
            errors.keys
        )
    }

    @Test
    fun validateProfile_acceptsValidProfile() {
        val errors = FormValidators.validateProfile(
            companyName = "Silvestre Climatização",
            cnpj = "68.989.057/0001-07",
            address = "Av. Djalma Batista, 100",
            city = "Manaus",
            cep = "69050-010",
            agency = "0001",
            checkingAccount = "12345-6",
            bankName = "Banco do Brasil",
            pixKey = "68.989.057/0001-07",
            phone = "(92) 99160-2490"
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun validateActivity_rejectsBlankAndInvalidPrice() {
        val errors = FormValidators.validateActivity("", "abc")
        assertTrue("description" in errors)
        assertTrue("unitPriceCents" in errors)
    }

    @Test
    fun validateProfile_rejectsInvalidPixAndMaskedFields() {
        val errors = FormValidators.validateProfile(
            companyName = "---",
            cnpj = "68.989.057/0001-AB",
            address = "Rua A, 10",
            city = "-AM",
            cep = "69050-ABC",
            agency = "0001",
            checkingAccount = "12345-6",
            bankName = "Banco",
            pixKey = "+abc",
            phone = "(92) 99160-ABCD"
        )
        assertTrue("companyName" in errors)
        assertTrue("cnpj" in errors)
        assertTrue("city" in errors)
        assertTrue("cep" in errors)
        assertTrue("pixKey" in errors)
        assertTrue("phone" in errors)
    }

    @Test
    fun validateProfile_rejectsPixKeyWithSpacesOrNonAscii_andAcceptsIntlPhone() {
        val withSpace = FormValidators.validateProfile(
            "Empresa", "68989057000107", "Rua A", "Manaus - AM", "69050010",
            "0001", "12345-6", "Banco", "chave com espaco", "92991602490"
        )
        assertTrue("pixKey" in withSpace)
        assertTrue("city" !in withSpace)

        val withAccent = FormValidators.validateProfile(
            "Empresa", "68989057000107", "Rua A", "Manaus", "69050010",
            "0001", "12345-6", "Banco", "joão@empresa.com", "92991602490"
        )
        assertTrue("pixKey" in withAccent)

        val validIntl = FormValidators.validateProfile(
            "Empresa", "68989057000107", "Rua A", "Manaus/AM", "69050010",
            "0001", "12345-6", "Banco", "+5592991602490", "92991602490"
        )
        assertTrue(validIntl.isEmpty())
    }

    @Test
    fun validateClient_rejectsLettersInTaxIdAndPhone() {
        val errors = FormValidators.validateClient(
            name = "João",
            taxId = "123.456.789-AB",
            phone = "92 99999-XXXX",
            location = "Centro"
        )
        assertTrue("taxId" in errors)
        assertTrue("phone" in errors)
    }

    @Test
    fun sanitizeTaxIdAndPhoneInput_keepsOnlyAsciiDigitsAndEnforcesLimits() {
        assertEquals("03877058213", Formatters.sanitizeTaxIdInput("038.770.582-13abc"))
        assertEquals("68989057000107", Formatters.sanitizeTaxIdInput("68.989.057/0001-079999"))
        assertEquals("", Formatters.sanitizeTaxIdInput("abc-./() "))
        assertEquals("92991602490", Formatters.sanitizePhoneInput("(92) 99160-2490+55"))
        assertEquals("9232345678", Formatters.sanitizePhoneInput("+92 3234-5678abc"))
    }

    @Test
    fun formatDateTimeAndFileSize_formatReadableLabels() {
        val millis = LocalDate.of(2026, 12, 22).atTime(0, 5).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals("22/12/2026 às 00:05", Formatters.formatDateTime(millis, ZoneOffset.UTC))
        assertEquals("512 B", Formatters.formatFileSize(512L))
        assertEquals("24 KB", Formatters.formatFileSize(24_576L))
        assertEquals("1,5 MB", Formatters.formatFileSize(1_572_864L))
    }

    @Test
    fun clientFormViewModel_sanitizesOnFieldChangeAndOnLegacyLoad() = runTest {
        val repo = InMemoryClientRepository()
        val created = repo.upsertClient(
            Client(
                id = 0L,
                name = "Cliente Legado",
                taxId = "038.770.582-13",
                phone = "(92) 99160-2490",
                location = "Centro"
            )
        )

        val vm = ClientFormViewModel(repo, created.id)
        advanceUntilIdle()

        assertEquals("03877058213", vm.state.value.taxId)
        assertEquals("92991602490", vm.state.value.phone)

        vm.onFieldChange("taxId", "68.989.057/0001-07XYZ99")
        vm.onFieldChange("phone", "(92) 98888-7777abc99")

        assertEquals("68989057000107", vm.state.value.taxId)
        assertEquals("92988887777", vm.state.value.phone)
    }
}
