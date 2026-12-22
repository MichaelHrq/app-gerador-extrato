package com.michaelhrq.geradorextrato.domain.model

/**
 * Perfil único editável da empresa emissora dos documentos.
 *
 * Todos os campos textuais abaixo são obrigatórios (não vazios após trim),
 * incluindo [city] para o campo 60 (Merchant City) do PIX BR Code.
 * Na v1.2 a opção de logo foi removida do app: [logoPath] permanece apenas com default `null`
 * para preservar compatibilidade binária e upgrades sem perda de dados no Room (`version = 1`).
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
