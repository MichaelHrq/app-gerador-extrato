package com.michaelhrq.geradorextrato.data.validation

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.format.DocumentFormatContract
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import java.text.Normalizer

/** Limites monetários e de quantidade (ver ARCHITECTURE.md, seção 9). */
object Limits {
    const val MAX_QUANTITY = 100_000
    const val MAX_UNIT_PRICE_CENTS = 100_000_000_00L
    const val MAX_NOTES_LENGTH = 1_000
}

/** Coletor de erros por campo. Lança [DomainException.ValidationException] se houver algum. */
internal class FieldErrors {
    private val errors = linkedMapOf<String, String>()

    fun add(field: String, message: String) {
        errors.putIfAbsent(field, message)
    }

    fun throwIfAny() {
        if (errors.isNotEmpty()) throw DomainException.ValidationException(errors.toMap())
    }
}

internal fun String.digitsOnly(): String = filter { it in '0'..'9' }

private val MASKED_NUMBER_REGEX = Regex("^[0-9()\\-./\\s]+$")
private val STATE_SUFFIX_REGEX = Regex("\\s*[-/]\\s*[A-Za-z]{2}$")
private val PLUS_PHONE_INPUT_REGEX = Regex("^\\+[0-9()\\-\\s]+$")
private val PLUS_PHONE_SANITIZED_REGEX = Regex("^\\+[0-9]{10,15}$")

private fun FieldErrors.requiredText(field: String, label: String, value: String, max: Int) {
    val v = value.trim()
    when {
        v.isEmpty() -> add(field, "Informe $label.")
        v.length > max -> add(field, "$label deve ter no máximo $max caracteres.")
    }
}

private fun FieldErrors.requiredPhone(field: String, value: String) {
    val v = value.trim()
    val digits = v.digitsOnly()
    when {
        v.isEmpty() -> add(field, "Informe o telefone.")
        v.length > 20 || !MASKED_NUMBER_REGEX.matches(v) ->
            add(field, "Telefone deve conter apenas números e máscara padrão.")
        digits.length != DocumentFormatContract.LANDLINE_PHONE_DIGITS &&
            digits.length != DocumentFormatContract.MOBILE_PHONE_DIGITS ->
            add(field, "Telefone deve ter 10 ou 11 dígitos (com DDD).")
    }
}

private fun FieldErrors.requiredTaxId(field: String, label: String, value: String, digitsError: String) {
    val v = value.trim()
    val digits = v.digitsOnly()
    when {
        v.isEmpty() -> add(field, "Informe $label.")
        v.length > 20 || !MASKED_NUMBER_REGEX.matches(v) ->
            add(field, "$label deve conter apenas números e máscara padrão.")
        digits.length != DocumentFormatContract.CPF_DIGITS &&
            digits.length != DocumentFormatContract.CNPJ_DIGITS -> add(field, digitsError)
    }
}

private fun FieldErrors.requiredPixKey(value: String) {
    val key = value.trim()
    when {
        key.isEmpty() -> add("pixKey", "Informe a chave PIX.")
        key.length > 77 -> add("pixKey", "A chave PIX deve ter no máximo 77 caracteres.")
        key.startsWith("+") -> {
            val sanitized = "+" + key.digitsOnly()
            if (!PLUS_PHONE_INPUT_REGEX.matches(key) || !PLUS_PHONE_SANITIZED_REGEX.matches(sanitized)) {
                add("pixKey", "Chave PIX de telefone inválida (use '+' seguido de 10 a 15 dígitos).")
            }
        }
        !key.all { it.code in 0x21..0x7E } ->
            add("pixKey", "Chave PIX não pode conter espaços nem caracteres acentuados ou inválidos.")
    }
}

private fun hasAsciiAlphanumericAfterAccentRemoval(value: String): Boolean =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }

object CompanyProfileValidator {
    /** Valida e retorna o perfil normalizado (`trim()` nos textos). */
    fun validate(profile: CompanyProfile): CompanyProfile {
        val e = FieldErrors()
        val companyName = profile.companyName.trim()
        e.requiredText("companyName", "o nome da empresa", companyName, 120)
        if (companyName.isNotEmpty() && !hasAsciiAlphanumericAfterAccentRemoval(companyName)) {
            e.add("companyName", "Nome da empresa deve conter ao menos uma letra ou número.")
        }

        e.requiredTaxId("cnpj", "o CNPJ", profile.cnpj, "CNPJ deve ter 14 dígitos (ou 11, se CPF).")
        e.requiredText("address", "o endereço", profile.address, 160)

        val city = profile.city.trim()
        val cityWithoutState = city.replace(STATE_SUFFIX_REGEX, "")
        when {
            city.isEmpty() -> e.add("city", "Informe a cidade.")
            city.length > 60 -> e.add("city", "A cidade deve ter no máximo 60 caracteres.")
            !hasAsciiAlphanumericAfterAccentRemoval(cityWithoutState) ->
                e.add("city", "Cidade deve conter ao menos uma letra ou número.")
        }

        val cep = profile.cep.trim()
        when {
            cep.isEmpty() -> e.add("cep", "Informe o CEP.")
            cep.length > 12 || !MASKED_NUMBER_REGEX.matches(cep) ->
                e.add("cep", "CEP deve conter apenas números e máscara padrão.")
            cep.digitsOnly().length != DocumentFormatContract.CEP_DIGITS -> e.add("cep", "CEP deve ter 8 dígitos.")
        }

        e.requiredText("agency", "a agência", profile.agency, 20)
        e.requiredText("checkingAccount", "a conta corrente", profile.checkingAccount, 30)
        e.requiredText("bankName", "o nome do banco", profile.bankName, 100)
        e.requiredPixKey(profile.pixKey)
        e.requiredPhone("phone", profile.phone)
        e.throwIfAny()

        return profile.copy(
            companyName = companyName,
            cnpj = profile.cnpj.digitsOnly(),
            address = profile.address.trim(),
            city = city,
            cep = cep.digitsOnly(),
            agency = profile.agency.trim(),
            checkingAccount = profile.checkingAccount.trim(),
            bankName = profile.bankName.trim(),
            pixKey = profile.pixKey.trim(),
            phone = profile.phone.digitsOnly(),
            logoPath = null
        )
    }
}

object ClientValidator {
    fun validate(client: Client): Client {
        val e = FieldErrors()
        e.requiredText("name", "o nome do cliente", client.name, 120)
        e.requiredTaxId("taxId", "o CPF ou CNPJ", client.taxId, "CPF deve ter 11 dígitos ou CNPJ 14 dígitos.")
        e.requiredPhone("phone", client.phone)
        e.requiredText("location", "a localização", client.location, 160)
        e.throwIfAny()
        return client.copy(
            name = client.name.trim(),
            taxId = client.taxId.digitsOnly(),
            phone = client.phone.digitsOnly(),
            location = client.location.trim()
        )
    }
}

object ActivityValidator {
    fun validate(activity: ActivityItem): ActivityItem {
        val e = FieldErrors()
        e.requiredText("description", "a descrição", activity.description, 160)
        if (activity.unitPriceCents < 0L) {
            e.add("unitPriceCents", "O preço não pode ser negativo.")
        } else if (activity.unitPriceCents > Limits.MAX_UNIT_PRICE_CENTS) {
            e.add("unitPriceCents", "Preço acima do limite permitido.")
        }
        e.throwIfAny()
        return activity.copy(description = activity.description.trim())
    }
}

/** Resultado da validação de um rascunho: itens normalizados e total em centavos. */
data class ValidatedDraft(val draft: ServiceDraft, val totalAmountCents: Long)

object ServiceDraftValidator {
    /** Valida o rascunho (exceto a existência do cliente, checada no repositório). */
    fun validate(draft: ServiceDraft): ValidatedDraft {
        val e = FieldErrors()
        if (draft.clientId <= 0L) e.add("clientId", "Selecione um cliente.")

        var total = 0L
        if (draft.items.isEmpty()) {
            e.add("items", "Adicione ao menos uma atividade.")
        } else {
            for ((index, item) in draft.items.withIndex()) {
                val n = index + 1
                when {
                    item.description.isBlank() ->
                        e.add("items", "Item $n: descrição obrigatória.")
                    item.quantity !in 1..Limits.MAX_QUANTITY ->
                        e.add("items", "Item $n: quantidade deve ser de 1 a ${Limits.MAX_QUANTITY}.")
                    item.unitPriceCents !in 0L..Limits.MAX_UNIT_PRICE_CENTS ->
                        e.add("items", "Item $n: preço unitário fora do limite permitido.")
                    else -> try {
                        total = Math.addExact(
                            total,
                            Math.multiplyExact(item.quantity.toLong(), item.unitPriceCents)
                        )
                    } catch (_: ArithmeticException) {
                        e.add("items", "Item $n: valor total excede o limite permitido.")
                    }
                }
            }
        }

        val notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() }
        if (notes != null && notes.length > Limits.MAX_NOTES_LENGTH) {
            e.add("notes", "Observações devem ter no máximo ${Limits.MAX_NOTES_LENGTH} caracteres.")
        }
        e.throwIfAny()

        return ValidatedDraft(
            draft = draft.copy(
                items = draft.items.map { it.copy(description = it.description.trim()) },
                notes = notes
            ),
            totalAmountCents = total
        )
    }
}