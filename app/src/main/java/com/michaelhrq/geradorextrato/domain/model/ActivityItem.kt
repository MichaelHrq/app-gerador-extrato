package com.michaelhrq.geradorextrato.domain.model

/**
 * Item do catálogo de atividades/serviços reutilizáveis.
 * Nomeado `ActivityItem` para evitar colisão de import com `android.app.Activity`.
 *
 * @property id Identificador local (`0L` para novo cadastro ainda não persistido).
 * @property description Descrição da atividade (obrigatório).
 * @property unitPriceCents Preço unitário em centavos (`>= 0L`, ex.: R$ 150,00 = `15000L`).
 */
data class ActivityItem(
    val id: Long = 0L,
    val description: String,
    val unitPriceCents: Long,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L
)
