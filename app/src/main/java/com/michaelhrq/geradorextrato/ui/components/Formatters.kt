package com.michaelhrq.geradorextrato.ui.components

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.format.DocumentFormatContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Teto de preço unitário do contrato (`0..100_000_000_00` centavos). */
const val MAX_UNIT_PRICE_CENTS = 100_000_000_00L

/** Teto de quantidade por item do contrato (`1..100_000`). */
const val MAX_QUANTITY = 100_000

object Formatters {

    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")
    private val validCharsRegex = Regex("[0-9.,]+")
    private val groupedThousandsRegex = Regex("\\d{1,3}(\\.\\d{3})+")
    private val dotDecimalRegex = Regex("\\d+\\.\\d{1,2}")

    /**
     * Formata centavos em BRL sem instanciar `NumberFormat`/`Locale` nem listas intermediárias.
     * `15000` -> `R$ 150,00`; `123456789` -> `R$ 1.234.567,89`.
     */
    fun formatCurrency(cents: Long): String {
        val negative = cents < 0
        val abs = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else Math.abs(cents)
        val reaisStr = (abs / 100).toString()
        val rest = (abs % 100).toInt()

        val sb = StringBuilder(reaisStr.length + 10)
        if (negative) sb.append('-')
        sb.append("R$ ")
        val len = reaisStr.length
        for (i in 0 until len) {
            if (i > 0 && (len - i) % 3 == 0) sb.append('.')
            sb.append(reaisStr[i])
        }
        sb.append(',')
        if (rest < 10) sb.append('0')
        sb.append(rest)
        return sb.toString()
    }

    /** `15000` -> `150,00` (sem símbolo), usado para preencher o campo de edição de preço. */
    fun formatPlainAmount(cents: Long): String = formatCurrency(cents).removePrefix("R$ ")

    /**
     * Converte o texto digitado pelo usuário em centavos.
     * Aceita `150`, `150,5`, `150,50`, `1.500,00`, `R$ 1.500,00` e `150.50`.
     * Retorna `null` quando o texto é inválido, negativo ou acima de [MAX_UNIT_PRICE_CENTS].
     */
    fun parseCurrencyToCents(input: String): Long? {
        val text = input.replace("R$", "").replace(" ", "").replace("\u00A0", "")
        if (text.isEmpty() || !validCharsRegex.matches(text)) return null

        val intPart: String
        val decPart: String
        if (text.contains(',')) {
            if (text.count { it == ',' } > 1) return null
            val idx = text.indexOf(',')
            val rawInt = text.substring(0, idx)
            decPart = text.substring(idx + 1)
            if (rawInt.contains('.') && !groupedThousandsRegex.matches(rawInt)) return null
            intPart = rawInt.replace(".", "")
        } else if (text.contains('.')) {
            when {
                groupedThousandsRegex.matches(text) -> {
                    intPart = text.replace(".", "")
                    decPart = ""
                }
                dotDecimalRegex.matches(text) -> {
                    intPart = text.substringBefore('.')
                    decPart = text.substringAfter('.')
                }
                else -> return null
            }
        } else {
            intPart = text
            decPart = ""
        }

        if (intPart.isEmpty() && decPart.isEmpty()) return null
        if (decPart.length > 2 || !decPart.all { it.isDigit() } || !intPart.all { it.isDigit() }) return null
        if (intPart.length > 11) return null
        val reais = if (intPart.isEmpty()) 0L else intPart.toLong()
        val cents = reais * 100 + decPart.padEnd(2, '0').toLong()
        return if (cents in 0..MAX_UNIT_PRICE_CENTS) cents else null
    }

    fun formatDate(date: LocalDate): String = date.format(dateFormatter)

    fun formatDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(dateTimeFormatter)

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> {
            val mbTenths = (bytes * 10L) / (1024L * 1024L)
            "${mbTenths / 10L},${mbTenths % 10L} MB"
        }
    }

    fun digitsOnly(text: String): String = text.filter { it in '0'..'9' }

    /** Aceita apenas dígitos ASCII `0-9`, limitado a 14 dígitos (CPF/CNPJ). */
    fun sanitizeTaxIdInput(raw: String): String =
        raw.filter { it in '0'..'9' }.take(DocumentFormatContract.MAX_TAX_ID_DIGITS)

    /** Aceita apenas dígitos ASCII `0-9`, limitado a 11 dígitos (telefone com DDD). */
    fun sanitizePhoneInput(raw: String): String =
        raw.filter { it in '0'..'9' }.take(DocumentFormatContract.MAX_PHONE_DIGITS)
}

/** Mensagem segura para exibir ao usuário a partir de qualquer erro. */
fun Throwable.toUserMessage(): String = when (this) {
    is DomainException -> message
    else -> "Algo deu errado. Tente novamente."
}
