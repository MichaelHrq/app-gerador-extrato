package com.michaelhrq.geradorextrato.ui.components

import com.michaelhrq.geradorextrato.domain.format.DocumentFormatContract
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile

/**
 * Validações de formulário no cliente, espelhando as regras de `docs/ARCHITECTURE.md` seção 4
 * (mesmas chaves de `DomainException.ValidationException.fieldErrors`).
 * A validação definitiva continua sendo a dos repositórios; esta evita ida e volta e dá feedback imediato.
 */
object FormValidators {

    private const val REQUIRED = "Campo obrigatório."

    private val MASKED_DIGITS_REGEX = Regex("^[0-9()\\s./-]+$")
    private val PIX_INTL_PHONE_REGEX = Regex("^\\+[0-9]{10,15}$")
    private val CITY_UF_SUFFIX_REGEX = Regex("\\s*[-/]\\s*[A-Za-z]{2}$")

    private fun hasAsciiAlnum(value: String): Boolean =
        java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .any { it.code < 128 && it.isLetterOrDigit() }

    private fun text(value: String, max: Int, label: String = ""): String? {
        val v = value.trim()
        return when {
            v.isEmpty() -> REQUIRED
            v.length > max -> "Máximo de $max caracteres${if (label.isNotEmpty()) " ($label)" else ""}."
            else -> null
        }
    }

    private fun companyNameOrNull(value: String): String? =
        text(value, 120) ?: if (hasAsciiAlnum(value)) null else "Informe um nome de empresa válido (letras ou números)."

    private fun digits(value: String, allowed: Set<Int>, message: String): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return REQUIRED
        if (!MASKED_DIGITS_REGEX.matches(trimmed)) return message
        val d = Formatters.digitsOnly(trimmed)
        return if (d.length in allowed) null else message
    }

    private fun phone(value: String) = digits(
        value,
        setOf(DocumentFormatContract.LANDLINE_PHONE_DIGITS, DocumentFormatContract.MOBILE_PHONE_DIGITS),
        "Informe o telefone com DDD (10 ou 11 dígitos)."
    )

    private fun cityOrNull(value: String): String? {
        val base = text(value, 60)
        if (base != null) return base
        val withoutUf = value.trim().replace(CITY_UF_SUFFIX_REGEX, "").trim()
        return if (withoutUf.isNotEmpty() && hasAsciiAlnum(withoutUf)) null
        else "Informe uma cidade válida (letras ou números)."
    }

    private fun pixKeyOrNull(value: String): String? {
        val v = value.trim()
        return when {
            v.isEmpty() -> REQUIRED
            v.length > 77 -> "Máximo de 77 caracteres."
            v.any { it.isWhitespace() } -> "A chave PIX não pode conter espaços."
            !v.all { it.code in 0x21..0x7E } -> "A chave PIX deve conter apenas caracteres ASCII válidos."
            v.startsWith("+") && !PIX_INTL_PHONE_REGEX.matches(v) ->
                "Chave PIX de telefone com '+' deve ter entre 10 e 15 dígitos (ex.: +5592991602490)."
            else -> null
        }
    }

    fun validateProfile(
        companyName: String, cnpj: String, address: String, city: String, cep: String,
        agency: String, checkingAccount: String, bankName: String, pixKey: String, phone: String
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        companyNameOrNull(companyName)?.let { errors["companyName"] = it }
        digits(
            cnpj,
            setOf(DocumentFormatContract.CPF_DIGITS, DocumentFormatContract.CNPJ_DIGITS),
            "Informe o CNPJ com 14 dígitos (ou CPF com 11)."
        )?.let { errors["cnpj"] = it }
        text(address, 160)?.let { errors["address"] = it }
        cityOrNull(city)?.let { errors["city"] = it }
        digits(cep, setOf(DocumentFormatContract.CEP_DIGITS), "O CEP deve ter 8 dígitos.")?.let { errors["cep"] = it }
        text(agency, 20)?.let { errors["agency"] = it }
        text(checkingAccount, 30)?.let { errors["checkingAccount"] = it }
        text(bankName, 100)?.let { errors["bankName"] = it }
        pixKeyOrNull(pixKey)?.let { errors["pixKey"] = it }
        phone(phone)?.let { errors["phone"] = it }
        return errors
    }

    fun validateProfile(profile: CompanyProfile): Map<String, String> = validateProfile(
        profile.companyName, profile.cnpj, profile.address, profile.city, profile.cep,
        profile.agency, profile.checkingAccount, profile.bankName, profile.pixKey, profile.phone
    )

    fun validateClient(name: String, taxId: String, phone: String, location: String): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        text(name, 120)?.let { errors["name"] = it }
        digits(
            taxId,
            setOf(DocumentFormatContract.CPF_DIGITS, DocumentFormatContract.CNPJ_DIGITS),
            "Informe CPF (11 dígitos) ou CNPJ (14 dígitos)."
        )?.let { errors["taxId"] = it }
        phone(phone)?.let { errors["phone"] = it }
        text(location, 160)?.let { errors["location"] = it }
        return errors
    }

    fun validateClient(client: Client) = validateClient(client.name, client.taxId, client.phone, client.location)

    fun validateActivity(description: String, priceText: String): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        text(description, 160)?.let { errors["description"] = it }
        if (priceText.isBlank()) errors["unitPriceCents"] = REQUIRED
        else if (Formatters.parseCurrencyToCents(priceText) == null) {
            errors["unitPriceCents"] = "Informe um valor válido em reais, por exemplo 150,00."
        }
        return errors
    }

    fun validateActivity(activity: ActivityItem): Map<String, String> = buildMap {
        text(activity.description, 160)?.let { put("description", it) }
        if (activity.unitPriceCents !in 0..MAX_UNIT_PRICE_CENTS) put("unitPriceCents", "Valor fora do limite permitido.")
    }
}
