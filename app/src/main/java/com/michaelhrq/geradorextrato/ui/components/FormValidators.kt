package com.michaelhrq.geradorextrato.ui.components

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

    private fun text(value: String, max: Int, label: String = ""): String? {
        val v = value.trim()
        return when {
            v.isEmpty() -> REQUIRED
            v.length > max -> "Máximo de $max caracteres${if (label.isNotEmpty()) " ($label)" else ""}."
            else -> null
        }
    }

    private fun digits(value: String, allowed: Set<Int>, message: String): String? {
        val d = Formatters.digitsOnly(value)
        return when {
            value.isBlank() -> REQUIRED
            d.length !in allowed -> message
            else -> null
        }
    }

    private fun phone(value: String) = digits(value, setOf(10, 11), "Informe o telefone com DDD (10 ou 11 dígitos).")

    private fun cityOrNull(value: String): String? {
        val base = text(value, 60) ?: run {
            val hasAlnum = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .any { it.code < 128 && it.isLetterOrDigit() }
            if (hasAlnum) null else "Informe uma cidade válida (letras ou números)."
        }
        return base
    }

    fun validateProfile(
        companyName: String, cnpj: String, address: String, city: String, cep: String,
        agency: String, checkingAccount: String, bankName: String, pixKey: String, phone: String
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        text(companyName, 120)?.let { errors["companyName"] = it }
        digits(cnpj, setOf(11, 14), "Informe o CNPJ com 14 dígitos (ou CPF com 11).")?.let { errors["cnpj"] = it }
        text(address, 160)?.let { errors["address"] = it }
        cityOrNull(city)?.let { errors["city"] = it }
        digits(cep, setOf(8), "O CEP deve ter 8 dígitos.")?.let { errors["cep"] = it }
        text(agency, 20)?.let { errors["agency"] = it }
        text(checkingAccount, 30)?.let { errors["checkingAccount"] = it }
        text(bankName, 100)?.let { errors["bankName"] = it }
        text(pixKey, 77)?.let { errors["pixKey"] = it }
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
        digits(taxId, setOf(11, 14), "Informe CPF (11 dígitos) ou CNPJ (14 dígitos).")?.let { errors["taxId"] = it }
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
