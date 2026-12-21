package com.michaelhrq.geradorextrato.pix.impl

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.pix.PixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import java.text.Normalizer
import java.util.Locale

/** Gerador de payload PIX estático (BR Code / EMV QRCPS-MPM) com CRC16-CCITT-FALSE. */
class EmvPixPayloadGenerator : PixPayloadGenerator {

    override fun generatePayload(request: PixPayloadRequest): String {
        if (request.amountCents < 0L) {
            throw DomainException.PixGenerationException("Valor do PIX não pode ser negativo.")
        }
        val pixKey = sanitizePixKey(request.pixKey)
        val name = normalizeText(request.merchantName, MAX_NAME)
        val city = normalizeText(stripStateSuffix(request.merchantCity), MAX_CITY)
        if (name.isEmpty()) throw DomainException.PixGenerationException("Nome do recebedor inválido para o PIX.")
        if (city.isEmpty()) throw DomainException.PixGenerationException("Cidade do recebedor inválida para o PIX.")
        val txId = request.txId.trim()
        if (txId.length !in 1..25 || !txId.all { it.isLetterOrDigit() && it.code < 128 || it == '*' }) {
            throw DomainException.PixGenerationException("Identificador (txid) do PIX inválido.")
        }

        val merchantAccount = tlv("00", "br.gov.bcb.pix") + tlv("01", pixKey)
        val body = buildString {
            append(tlv("00", "01"))
            append(tlv("26", merchantAccount))
            append(tlv("52", "0000"))
            append(tlv("53", "986"))
            if (request.amountCents > 0L) append(tlv("54", formatAmount(request.amountCents)))
            append(tlv("58", "BR"))
            append(tlv("59", name))
            append(tlv("60", city))
            append(tlv("62", tlv("05", txId)))
            append("6304")
        }
        return body + computeCrc16(body)
    }

    override fun computeCrc16(payloadWithCrcHeader: String): String {
        var crc = 0xFFFF
        for (byte in payloadWithCrcHeader.toByteArray(Charsets.US_ASCII)) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return String.format(Locale.US, "%04X", crc and 0xFFFF)
    }

    private fun tlv(id: String, value: String): String {
        if (value.length > 99) throw DomainException.PixGenerationException("Campo $id do PIX excede 99 caracteres.")
        return id + String.format(Locale.US, "%02d", value.length) + value
    }

    private fun formatAmount(cents: Long): String =
        String.format(Locale.US, "%d.%02d", cents / 100, cents % 100)

    internal fun sanitizePixKey(raw: String): String {
        val key = raw.trim()
        if (key.isEmpty() || key.length > 77) {
            throw DomainException.PixGenerationException("Chave PIX deve ter de 1 a 77 caracteres.")
        }
        if (key.startsWith("+")) {
            val sanitized = "+" + key.filter { it in '0'..'9' }
            if (!PLUS_PHONE_INPUT_REGEX.matches(key) || !PLUS_PHONE_SANITIZED_REGEX.matches(sanitized)) {
                throw DomainException.PixGenerationException("Chave PIX de telefone inválida.")
            }
            return sanitized
        }
        if (!key.all { it.code in 0x21..0x7E }) {
            throw DomainException.PixGenerationException(
                "Chave PIX não pode conter espaços ou caracteres fora do padrão ASCII."
            )
        }
        val result = when {
            key.contains('@') -> key.lowercase(Locale.ROOT)
            UUID_REGEX.matches(key) -> key.lowercase(Locale.ROOT)
            key.any { it == '.' || it == '/' || it == '-' } &&
                key.filter { it in '0'..'9' }.length.let { it == 11 || it == 14 } &&
                key.all { it in '0'..'9' || it == '.' || it == '/' || it == '-' } ->
                key.filter { it in '0'..'9' }
            else -> key
        }
        if (result.length > 77 || result.isEmpty()) {
            throw DomainException.PixGenerationException("Chave PIX inválida.")
        }
        return result
    }

    internal fun stripStateSuffix(city: String): String = city.trim().replace(STATE_SUFFIX_REGEX, "")

    internal fun normalizeText(input: String, maxLength: Int): String {
        val ascii = Normalizer.normalize(input, Normalizer.Form.NFD).replace(DIACRITICS, "")
        val cleaned = ascii.uppercase(Locale.ROOT)
            .replace(NON_ALNUM_SPACE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
        return cleaned.take(maxLength).trimEnd()
    }

    private companion object {
        const val MAX_NAME = 25
        const val MAX_CITY = 15
        val UUID_REGEX =
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        val PLUS_PHONE_INPUT_REGEX = Regex("^\\+[0-9()\\-\\s]+$")
        val PLUS_PHONE_SANITIZED_REGEX = Regex("^\\+[0-9]{10,15}$")
        val STATE_SUFFIX_REGEX = Regex("\\s*[-/]\\s*[A-Za-z]{2}$")
        val DIACRITICS = Regex("\\p{Mn}+")
        val NON_ALNUM_SPACE = Regex("[^A-Z0-9 ]")
        val MULTI_SPACE = Regex(" +")
    }
}