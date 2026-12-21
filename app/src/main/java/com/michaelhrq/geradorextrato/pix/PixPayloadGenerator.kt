package com.michaelhrq.geradorextrato.pix

import com.michaelhrq.geradorextrato.domain.error.DomainException

/**
 * Parâmetros necessários para geração do payload PIX estático no padrão oficial BR Code (EMV QRCPS-MPM).
 *
 * @property pixKey Chave PIX do recebedor (CPF, CNPJ, E-mail, Telefone ou Chave Aleatória EVP).
 * @property merchantName Nome da empresa recebedora (será normalizado para ASCII maiúsculo, máx. 25 chars).
 * @property merchantCity Cidade da empresa recebedora (obrigatório; ASCII maiúsculo sem acentos, máx. 15 chars).
 * @property amountCents Valor total em centavos (`>= 0L`). Quando `> 0L`, gera o campo EMV `54`; quando `0L`, omite o campo `54`.
 * @property txId Identificador da transação no subcampo `62.05` (padrão oficial estático `"***"`).
 */
data class PixPayloadRequest(
    val pixKey: String,
    val merchantName: String,
    val merchantCity: String,
    val amountCents: Long,
    val txId: String = "***"
)

/**
 * Contrato do gerador de payload textual PIX BR Code (EMV + CRC16-CCITT).
 * Implementado pelo Back-end (Issue #2).
 */
interface PixPayloadGenerator {

    /**
     * Monta o payload completo EMV BR Code encerrando com `6304` + 4 dígitos hexadecimais do CRC16-CCITT.
     *
     * @throws DomainException.PixGenerationException se `pixKey`, `merchantName`, `merchantCity` ou `amountCents` forem inválidos.
     */
    fun generatePayload(request: PixPayloadRequest): String

    /**
     * Calcula o CRC16-CCITT (`polinômio = 0x1021`, `valor inicial = 0xFFFF`) em 4 caracteres hexadecimais maiúsculos (`0000`..`FFFF`)
     * sobre a string completa do payload incluindo o sufixo `"6304"`.
     */
    fun computeCrc16(payloadWithCrcHeader: String): String
}
