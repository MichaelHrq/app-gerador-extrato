package com.michaelhrq.geradorextrato.ui.components

import com.michaelhrq.geradorextrato.domain.error.DomainException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Teto de preço unitário do contrato (`0..100_000_000_00` centavos). */
const val MAX_UNIT_PRICE_CENTS = 100_000_000_00L

/** Teto de quantidade por item do contrato (`1..100_000`). */
const val MAX_QUANTITY = 100_000

object Formatters {

    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** `15000` -> `R$ 150,00`; `123456789` -> `R$ 1.234.567,89`. */
    fun formatCurrency(cents: Long): String {
        val negative = cents < 0
        val abs = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else Math.abs(cents)
        val reais = (abs / 100).toString().reversed().chunked(3).joinToString(".").reversed()
        val rest = (abs % 100).toString().padStart(2, '0')
        return (if (negative) "-" else "") + "R$ $reais,$rest"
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
        if (text.isEmpty() || !text.matches(Regex("[0-9.,]+"))) return null

        val intPart: String
        val decPart: String
        if (text.contains(',')) {
            if (text.count { it == ',' } > 1) return null
            val idx = text.indexOf(',')
            val rawInt = text.substring(0, idx)
            decPart = text.substring(idx + 1)
            if (rawInt.contains('.') && !rawInt.matches(Regex("\\d{1,3}(\\.\\d{3})+"))) return null
            intPart = rawInt.replace(".", "")
        } else if (text.contains('.')) {
            when {
                text.matches(Regex("\\d{1,3}(\\.\\d{3})+")) -> {
                    intPart = text.replace(".", "")
                    decPart = ""
                }
                text.matches(Regex("\\d+\\.\\d{1,2}")) -> {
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

    fun digitsOnly(text: String): String = text.filter { it.isDigit() }
}

/** Mensagem segura para exibir ao usuário a partir de qualquer erro. */
fun Throwable.toUserMessage(): String = when (this) {
    is DomainException -> message
    else -> "Algo deu errado. Tente novamente."
}
