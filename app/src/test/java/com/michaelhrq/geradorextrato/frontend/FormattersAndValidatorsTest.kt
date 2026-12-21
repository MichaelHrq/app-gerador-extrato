package com.michaelhrq.geradorextrato.frontend

import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.Formatters
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersAndValidatorsTest {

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
}
