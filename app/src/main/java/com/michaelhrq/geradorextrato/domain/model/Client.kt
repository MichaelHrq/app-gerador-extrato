package com.michaelhrq.geradorextrato.domain.model

/**
 * Cliente destinatário de Orçamentos e Recibos.
 *
 * @property id Identificador local (`0L` para novo cadastro ainda não persistido).
 * @property name Nome completo ou razão social (obrigatório).
 * @property taxId CPF (11 dígitos) ou CNPJ (14 dígitos), aceitando pontuação na entrada (obrigatório).
 * @property phone Telefone de contato (obrigatório).
 * @property location Endereço/localização exibido no bloco do cliente no PDF A4 (obrigatório).
 */
data class Client(
    val id: Long = 0L,
    val name: String,
    val taxId: String,
    val phone: String,
    val location: String,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L
)
