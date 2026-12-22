package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.data.validation.ActivityValidator
import com.michaelhrq.geradorextrato.data.validation.ClientValidator
import com.michaelhrq.geradorextrato.data.validation.CompanyProfileValidator
import com.michaelhrq.geradorextrato.data.validation.ServiceDraftValidator
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceItemDraft
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ValidatorsTest {

    private fun profile() = CompanyProfile(
        companyName = "Silvestre Climatização", cnpj = "68.989.057/0001-07",
        address = "R. Jacamim, 324", city = "Manaus", cep = "69021-530",
        agency = "0001", checkingAccount = "383142050-0", bankName = "Banco X",
        pixKey = "68989057000107", phone = "(92) 91602-490"
    )

    private fun errorsOf(block: () -> Unit): Map<String, String> {
        try {
            block()
        } catch (e: DomainException.ValidationException) {
            return e.fieldErrors
        }
        fail("esperava ValidationException")
        return emptyMap()
    }

    // --- Perfil ---
    @Test fun profile_valid_normalizesDigitsAndForcesNullLogo() {
        val v = CompanyProfileValidator.validate(
            profile().copy(
                companyName = "  Silvestre  ",
                cnpj = "68.989.057/0001-07",
                cep = "69021-530",
                phone = "(92) 99160-2490",
                logoPath = "/data/user/0/app/files/company_logo/logo.png"
            )
        )
        assertEquals("Silvestre", v.companyName)
        assertEquals("68989057000107", v.cnpj)
        assertEquals("69021530", v.cep)
        assertEquals("92991602490", v.phone)
        assertNull(v.logoPath)
    }

    @Test fun profile_allRequiredFieldsReported() {
        val e = errorsOf {
            CompanyProfileValidator.validate(
                CompanyProfile("", "", "", "", "", "", "", "", "", "")
            )
        }
        assertEquals(
            setOf("companyName", "cnpj", "address", "city", "cep", "agency", "checkingAccount", "bankName", "pixKey", "phone"),
            e.keys
        )
    }

    @Test fun profile_cityRequired_andMustHaveAlnum() {
        assertTrue("city" in errorsOf { CompanyProfileValidator.validate(profile().copy(city = "   ")) })
        assertTrue("city" in errorsOf { CompanyProfileValidator.validate(profile().copy(city = "---")) })
        assertTrue("city" in errorsOf { CompanyProfileValidator.validate(profile().copy(city = "-AM")) })
        assertTrue("city" in errorsOf { CompanyProfileValidator.validate(profile().copy(city = " / SP ")) })
        CompanyProfileValidator.validate(profile().copy(city = "São Luís"))
        CompanyProfileValidator.validate(profile().copy(city = "Manaus-AM"))
    }

    @Test fun profile_companyNameMustHaveAlnum() {
        assertTrue("companyName" in errorsOf { CompanyProfileValidator.validate(profile().copy(companyName = "---")) })
        assertTrue("companyName" in errorsOf { CompanyProfileValidator.validate(profile().copy(companyName = "!!!")) })
    }

    @Test fun profile_pixKeyRules() {
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "joão@email.com")) })
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "minha chave")) })
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "+")) })
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "+123")) })
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "+55 92 abc")) })
        CompanyProfileValidator.validate(profile().copy(pixKey = "+5592991602490"))
        CompanyProfileValidator.validate(profile().copy(pixKey = "+55 (92) 99160-2490"))
        CompanyProfileValidator.validate(profile().copy(pixKey = "contato@empresa.com.br"))
    }

    @Test fun profile_formatRules() {
        assertTrue("cnpj" in errorsOf { CompanyProfileValidator.validate(profile().copy(cnpj = "123")) })
        assertTrue("cnpj" in errorsOf { CompanyProfileValidator.validate(profile().copy(cnpj = "68.989.057/0001-07 abc")) })
        assertTrue("cep" in errorsOf { CompanyProfileValidator.validate(profile().copy(cep = "1234-567")) })
        assertTrue("cep" in errorsOf { CompanyProfileValidator.validate(profile().copy(cep = "69021-530x")) })
        assertTrue("phone" in errorsOf { CompanyProfileValidator.validate(profile().copy(phone = "123")) })
        assertTrue("phone" in errorsOf { CompanyProfileValidator.validate(profile().copy(phone = "(92) 99160-2490 tel")) })
        assertTrue("phone" in errorsOf { CompanyProfileValidator.validate(profile().copy(phone = "92991602490" + "-".repeat(15))) })
        assertTrue("pixKey" in errorsOf { CompanyProfileValidator.validate(profile().copy(pixKey = "x".repeat(78))) })
        CompanyProfileValidator.validate(profile().copy(cnpj = "529.982.247-25"))
    }

    // --- Cliente ---
    @Test fun client_valid_cpfAndCnpjNormalizedToDigits() {
        val c = Client(name = "  João  ", taxId = "529.982.247-25", phone = "(92) 99160-2490", location = " Manaus ")
        val validCpf = ClientValidator.validate(c)
        assertEquals("João", validCpf.name)
        assertEquals("52998224725", validCpf.taxId)
        assertEquals("92991602490", validCpf.phone)
        assertEquals("Manaus", validCpf.location)

        val validCnpj = ClientValidator.validate(c.copy(taxId = "68.989.057/0001-07", phone = "(92) 3234-5678"))
        assertEquals("68989057000107", validCnpj.taxId)
        assertEquals("9232345678", validCnpj.phone)
    }

    @Test fun client_invalid() {
        val e = errorsOf { ClientValidator.validate(Client(name = " ", taxId = "123", phone = "1", location = "")) }
        assertEquals(setOf("name", "taxId", "phone", "location"), e.keys)
        assertTrue("taxId" in errorsOf {
            ClientValidator.validate(Client(name = "João", taxId = "529.982.247-25x", phone = "92991602490", location = "Manaus"))
        })
        assertTrue("phone" in errorsOf {
            ClientValidator.validate(Client(name = "João", taxId = "529.982.247-25", phone = "tel 92991602490", location = "Manaus"))
        })
    }

    // --- Atividade ---
    @Test fun activity_rules() {
        assertEquals(setOf("description", "unitPriceCents"), errorsOf {
            ActivityValidator.validate(ActivityItem(description = " ", unitPriceCents = -1))
        }.keys)
        assertEquals(0L, ActivityValidator.validate(ActivityItem(description = "Grátis", unitPriceCents = 0)).unitPriceCents)
        assertTrue("unitPriceCents" in errorsOf {
            ActivityValidator.validate(ActivityItem(description = "x", unitPriceCents = 100_000_000_01L))
        })
    }

    // --- Rascunho de serviço ---
    private fun draft(vararg items: ServiceItemDraft, clientId: Long = 1L, notes: String? = null) = ServiceDraft(
        clientId = clientId, items = items.toList(), documentType = DocumentType.RECIBO,
        serviceDate = LocalDate.of(2026, 12, 21), notes = notes
    )

    @Test fun draft_totalIsSumOfQuantityTimesPrice() {
        val v = ServiceDraftValidator.validate(
            draft(
                ServiceItemDraft(1L, " Higienização ", 15000L, 2),
                ServiceItemDraft(null, "Gás", 1050L, 3)
            )
        )
        assertEquals(2 * 15000L + 3 * 1050L, v.totalAmountCents)
        assertEquals("Higienização", v.draft.items[0].description)
    }

    @Test fun draft_requiresClientAndItems() {
        assertEquals(setOf("clientId", "items"), errorsOf { ServiceDraftValidator.validate(draft(clientId = 0L)) }.keys)
    }

    @Test fun draft_itemRules() {
        assertTrue("items" in errorsOf { ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", 100, 0))) })
        assertTrue("items" in errorsOf { ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", 100, 100_001))) })
        assertTrue("items" in errorsOf { ServiceDraftValidator.validate(draft(ServiceItemDraft(null, " ", 100, 1))) })
        assertTrue("items" in errorsOf { ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", -1, 1))) })
    }

    @Test fun draft_overflowIsRejected() {
        val big = 100_000_000_00L
        val items = Array(1_000) { ServiceItemDraft(null, "a", big, 100_000) }
        // 1000 * 100000 * 1e10 = 1e18 (cabe); 10x mais estoura Long.
        ServiceDraftValidator.validate(draft(*items))
        val more = Array(10_000) { ServiceItemDraft(null, "a", big, 100_000) }
        assertTrue("items" in errorsOf { ServiceDraftValidator.validate(draft(*more)) })
    }

    @Test fun draft_notesAreTrimmedAndBlankBecomesNull() {
        assertNull(ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", 1, 1), notes = "   ")).draft.notes)
        assertEquals("ok", ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", 1, 1), notes = " ok ")).draft.notes)
        assertTrue("notes" in errorsOf {
            ServiceDraftValidator.validate(draft(ServiceItemDraft(null, "a", 1, 1), notes = "x".repeat(1001)))
        })
    }
}