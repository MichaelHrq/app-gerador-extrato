package com.michaelhrq.geradorextrato.domain.format

/**
 * Constantes contratuais de sanitização numérica (`0-9`) e formatação de documentos/telefones (v1.2).
 *
 * Regras obrigatórias compartilhadas entre Front-end (Issue #16) e Back-end (Issue #15):
 * - Nos inputs de CPF/CNPJ (`cnpj` no Perfil e `taxId` em Clientes), aceitar apenas dígitos ASCII `'0'..'9'`,
 *   limitados a [MAX_TAX_ID_DIGITS] (`14`).
 * - Nos inputs de Telefone (`phone` no Perfil e `phone` em Clientes), aceitar apenas dígitos ASCII `'0'..'9'`,
 *   limitados a [MAX_PHONE_DIGITS] (`11`).
 * - No PDF A4 gerado (`PdfFormatters` / `AndroidServicePdfGenerator`), formatar:
 *   - [CPF_DIGITS] (`11` dígitos) -> `000.000.000-00`
 *   - [CNPJ_DIGITS] (`14` dígitos) -> `00.000.000/0000-00`
 *   - [LANDLINE_PHONE_DIGITS] (`10` dígitos) -> `(00) 0000-0000`
 *   - [MOBILE_PHONE_DIGITS] (`11` dígitos) -> `(00) 00000-0000`
 *   - Qualquer outro comprimento ou conteúdo legado inesperado -> retornar `raw.trim()` sem truncar nem lançar erro.
 */
object DocumentFormatContract {
    const val CPF_DIGITS = 11
    const val CNPJ_DIGITS = 14
    const val MAX_TAX_ID_DIGITS = CNPJ_DIGITS

    const val LANDLINE_PHONE_DIGITS = 10
    const val MOBILE_PHONE_DIGITS = 11
    const val MAX_PHONE_DIGITS = MOBILE_PHONE_DIGITS

    const val CEP_DIGITS = 8
}
