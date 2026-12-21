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