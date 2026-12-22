package com.michaelhrq.geradorextrato.pdf.impl

import com.michaelhrq.geradorextrato.domain.format.DocumentFormatContract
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

    /**
     * Formata CPF (`11` dígitos -> `000.000.000-00`) ou CNPJ (`14` dígitos -> `00.000.000/0000-00`).
     * Para comprimentos diferentes ou entradas contendo letras, retorna `raw.trim()` sem lançar erro.
     */
    fun formatTaxId(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.any { it.isLetter() }) return trimmed
        val d = trimmed.filter { it in '0'..'9' }
        return when (d.length) {
            DocumentFormatContract.CPF_DIGITS ->
                "${d.substring(0, 3)}.${d.substring(3, 6)}.${d.substring(6, 9)}-${d.substring(9, 11)}"
            DocumentFormatContract.CNPJ_DIGITS ->
                "${d.substring(0, 2)}.${d.substring(2, 5)}.${d.substring(5, 8)}/${d.substring(8, 12)}-${d.substring(12, 14)}"
            else -> trimmed
        }
    }

    /**
     * Formata telefone brasileiro: `11` dígitos -> `(00) 00000-0000`, `10` dígitos -> `(00) 0000-0000`.
     * Para comprimentos diferentes ou entradas contendo letras, retorna `raw.trim()` sem lançar erro.
     */
    fun formatPhone(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.any { it.isLetter() }) return trimmed
        val d = trimmed.filter { it in '0'..'9' }
        return when (d.length) {
            DocumentFormatContract.MOBILE_PHONE_DIGITS ->
                "(${d.substring(0, 2)}) ${d.substring(2, 7)}-${d.substring(7, 11)}"
            DocumentFormatContract.LANDLINE_PHONE_DIGITS ->
                "(${d.substring(0, 2)}) ${d.substring(2, 6)}-${d.substring(6, 10)}"
            else -> trimmed
        }
    }

    /**
     * Formata CEP (`8` dígitos -> `00000-000`).
     * Para comprimentos diferentes ou entradas contendo letras, retorna `raw.trim()` sem lançar erro.
     */
    fun formatCep(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.any { it.isLetter() }) return trimmed
        val d = trimmed.filter { it in '0'..'9' }
        return if (d.length == DocumentFormatContract.CEP_DIGITS) {
            "${d.substring(0, 5)}-${d.substring(5, 8)}"
        } else {
            trimmed
        }
    }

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