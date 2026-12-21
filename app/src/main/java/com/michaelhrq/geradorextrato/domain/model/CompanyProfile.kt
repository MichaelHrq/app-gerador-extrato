package com.michaelhrq.geradorextrato.domain.model

/**
 * Perfil único editável da empresa emissora dos documentos.
 *
 * Todos os campos textuais abaixo são obrigatórios (não vazios após trim),
 * incluindo [city] para o campo 60 (Merchant City) do PIX BR Code.
 * Apenas [logoPath] é opcional (caminho absoluto da imagem copiada para `filesDir` do app).
 */
data class CompanyProfile(
    val companyName: String,
    val cnpj: String,
    val address: String,
    val city: String,
    val cep: String,
    val agency: String,
    val checkingAccount: String,
    val bankName: String,
    val pixKey: String,
    val phone: String,
    val logoPath: String? = null,
    val updatedAtEpochMillis: Long = 0L
)
