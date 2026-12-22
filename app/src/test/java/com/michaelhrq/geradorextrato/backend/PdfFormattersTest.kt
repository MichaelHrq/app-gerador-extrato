package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.domain.model.ClientSnapshot
import com.michaelhrq.geradorextrato.domain.model.CompanySnapshot
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.pdf.impl.PdfFormatters
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfFormattersTest {
    @Test fun formatCents_ptBr() {
        assertEquals("0,00", PdfFormatters.formatCents(0))
        assertEquals("0,05", PdfFormatters.formatCents(5))
        assertEquals("150,00", PdfFormatters.formatCents(15000))
        assertEquals("1.234,56", PdfFormatters.formatCents(123456))
        assertEquals("1.234.567,89", PdfFormatters.formatCents(123456789))
        assertEquals("R$ 150,00", PdfFormatters.formatCurrency(15000))
    }

    @Test fun formatDate_ddMMyyyy() {
        assertEquals("21/12/2026", PdfFormatters.formatDate(LocalDate.of(2026, 12, 21)))
        assertEquals("05/01/2026", PdfFormatters.formatDate(LocalDate.of(2026, 1, 5)))
    }

    @Test fun formatTaxId_formatsCpfCnpjAndFallsBackSafely() {
        assertEquals("038.770.582-13", PdfFormatters.formatTaxId("03877058213"))
        assertEquals("038.770.582-13", PdfFormatters.formatTaxId(" 038.770.582-13 "))
        assertEquals("68.989.057/0001-07", PdfFormatters.formatTaxId("68989057000107"))
        assertEquals("68.989.057/0001-07", PdfFormatters.formatTaxId("68.989.057/0001-07"))
        // Fallbacks seguros
        assertEquals("12345", PdfFormatters.formatTaxId("  12345  "))
        assertEquals("123456789012", PdfFormatters.formatTaxId("123456789012"))
        assertEquals("ABC03877058213", PdfFormatters.formatTaxId(" ABC03877058213 "))
        assertEquals("", PdfFormatters.formatTaxId("   "))
    }

    @Test fun formatPhone_formats10And11DigitsAndFallsBackSafely() {
        assertEquals("(92) 99160-2490", PdfFormatters.formatPhone("92991602490"))
        assertEquals("(92) 99160-2490", PdfFormatters.formatPhone("(92) 99160-2490"))
        assertEquals("(92) 3234-5678", PdfFormatters.formatPhone("9232345678"))
        assertEquals("(92) 3234-5678", PdfFormatters.formatPhone("92-3234-5678"))
        // Fallbacks seguros
        assertEquals("0800123", PdfFormatters.formatPhone("  0800123  "))
        assertEquals("tel 92991602490", PdfFormatters.formatPhone("tel 92991602490"))
        assertEquals("", PdfFormatters.formatPhone("  "))
    }

    @Test fun formatCep_formats8DigitsAndFallsBackSafely() {
        assertEquals("69021-530", PdfFormatters.formatCep("69021530"))
        assertEquals("69021-530", PdfFormatters.formatCep("69021-530"))
        assertEquals("69021", PdfFormatters.formatCep(" 69021 "))
        assertEquals("69021530X", PdfFormatters.formatCep("69021530X"))
    }

    @Test fun addressLine_avoidsDuplicatedCity() {
        assertEquals("R. Jacamim, 324 - Manaus", PdfFormatters.addressLine("R. Jacamim, 324", "Manaus"))
        assertEquals("R. Jacamim, 324 - Manaus", PdfFormatters.addressLine("R. Jacamim, 324 - Manaus", "Manaus"))
    }

    @Test fun fileName_isDeterministicAndSafe() {
        val s = ServiceRecord(
            id = 7, documentType = DocumentType.ORCAMENTO, serviceDate = LocalDate.of(2026, 12, 21),
            notes = null,
            companySnapshot = CompanySnapshot("../x", "1", "a", "c", "1", "1", "1", "b", "k", "1"),
            clientSnapshot = ClientSnapshot(1, "../../evil", "1", "1", "l"),
            items = emptyList(), totalAmountCents = 0, createdAtEpochMillis = 0
        )
        assertEquals("orcamento_7_20261221.pdf", PdfFormatters.fileName(s))
        assertEquals("recibo_7_20261221.pdf", PdfFormatters.fileName(s.copy(documentType = DocumentType.RECIBO)))
    }
}