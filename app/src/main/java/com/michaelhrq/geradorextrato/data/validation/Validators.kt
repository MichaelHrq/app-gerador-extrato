package com.michaelhrq.geradorextrato.data.validation

import com.michaelhrq.geradorextrato.domain.error.DomainException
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

private fun FieldErrors.requiredText(field: String, label: String, value: String, max: Int) {
    val v = value.trim()
    when {
        v.isEmpty() -> add(field, "Informe $label.")
        v.length > max -> add(field, "$label deve ter no máximo $max caracteres.")
    }
}

private fun FieldErrors.requiredPhone(field: String, value: String) {
    val digits = value.digitsOnly()
    when {
        value.isBlank() -> add(field, "Informe o telefone.")
        digits.length != 10 && digits.length != 11 ->
            add(field, "Telefone deve ter 10 ou 11 dígitos (com DDD).")
    }
}

private fun hasAsciiAlphanumericAfterAccentRemoval(value: String): Boolean =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }

object CompanyProfileValidator {
    /** Valida e retorna o perfil normalizado (`trim()` nos textos). */
    fun validate(profile: CompanyProfile): CompanyProfile {
        val e = FieldErrors()
        e.requiredText("companyName", "o nome da empresa", profile.companyName, 120)

        val cnpjDigits = profile.cnpj.digitsOnly()
        when {
            profile.cnpj.isBlank() -> e.add("cnpj", "Informe o CNPJ.")
            cnpjDigits.length != 14 && cnpjDigits.length != 11 ->
                e.add("cnpj", "CNPJ deve ter 14 dígitos (ou 11, se CPF).")
        }

        e.requiredText("address", "o endereço", profile.address, 160)

        val city = profile.city.trim()
        when {
            city.isEmpty() -> e.add("city", "Informe a cidade.")
            city.length > 60 -> e.add("city", "A cidade deve ter no máximo 60 caracteres.")
            !hasAsciiAlphanumericAfterAccentRemoval(city) ->
                e.add("city", "Cidade deve conter ao menos uma letra ou número.")
        }

        when {
            profile.cep.isBlank() -> e.add("cep", "Informe o CEP.")
            profile.cep.digitsOnly().length != 8 -> e.add("cep", "CEP deve ter 8 dígitos.")
        }

        e.requiredText("agency", "a agência", profile.agency, 20)
        e.requiredText("checkingAccount", "a conta corrente", profile.checkingAccount, 30)
        e.requiredText("bankName", "o nome do banco", profile.bankName, 100)
        e.requiredText("pixKey", "a chave PIX", profile.pixKey, 77)
        e.requiredPhone("phone", profile.phone)
        e.throwIfAny()

        return profile.copy(
            companyName = profile.companyName.trim(),
            cnpj = profile.cnpj.trim(),
            address = profile.address.trim(),
            city = city,
            cep = profile.cep.trim(),
            agency = profile.agency.trim(),
            checkingAccount = profile.checkingAccount.trim(),
            bankName = profile.bankName.trim(),
            pixKey = profile.pixKey.trim(),
            phone = profile.phone.trim(),
            logoPath = profile.logoPath?.trim()?.takeIf { it.isNotEmpty() }
        )
    }
}

object ClientValidator {
    fun validate(client: Client): Client {
        val e = FieldErrors()
        e.requiredText("name", "o nome do cliente", client.name, 120)
        val digits = client.taxId.digitsOnly()
        when {
            client.taxId.isBlank() -> e.add("taxId", "Informe o CPF ou CNPJ.")
            digits.length != 11 && digits.length != 14 ->
                e.add("taxId", "CPF deve ter 11 dígitos ou CNPJ 14 dígitos.")
        }
        e.requiredPhone("phone", client.phone)
        e.requiredText("location", "a localização", client.location, 160)
        e.throwIfAny()
        return client.copy(
            name = client.name.trim(),
            taxId = client.taxId.trim(),
            phone = client.phone.trim(),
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