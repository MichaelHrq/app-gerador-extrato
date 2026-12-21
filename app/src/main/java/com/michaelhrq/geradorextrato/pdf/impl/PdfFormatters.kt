package com.michaelhrq.geradorextrato.pdf.impl

import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import java.time.LocalDate
import java.util.Locale

/** Formatação pura (sem Android) usada pelo PDF; independe do Locale do aparelho. */
internal object PdfFormatters {

    /** `15000L` -> `"150,00"`; `123456789L` -> `"1.234.567,89"`. */
    fun formatCents(cents: Long): String {
        val negative = cents < 0
        val abs = Math.abs(cents)
        val intPart = (abs / 100).toString()
        val grouped = intPart.reversed().chunked(3).joinToString(".").reversed()
        return (if (negative) "-" else "") + grouped + "," + (abs % 100).toString().padStart(2, '0')
    }

    fun formatCurrency(cents: Long): String = "R$ " + formatCents(cents)

    fun formatDate(date: LocalDate): String =
        String.format(Locale.US, "%02d/%02d/%04d", date.dayOfMonth, date.monthValue, date.year)

    /** `<orcamento|recibo>_<id>_<yyyyMMdd>.pdf` (determinístico, sem texto livre). */
    fun fileName(service: ServiceRecord): String {
        val d = service.serviceDate
        return String.format(
            Locale.US,
            "%s_%d_%04d%02d%02d.pdf",
            service.documentType.filePrefix, service.id, d.year, d.monthValue, d.dayOfMonth
        )
    }

    /** Evita repetir a cidade quando o endereço já a contém. */
    fun addressLine(address: String, city: String): String =
        if (city.isBlank() || address.contains(city, ignoreCase = true)) address.trim()
        else "${address.trim()} - ${city.trim()}"
}