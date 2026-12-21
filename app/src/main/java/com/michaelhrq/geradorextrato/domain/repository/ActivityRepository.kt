package com.michaelhrq.geradorextrato.domain.repository

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência para o catálogo de Atividades.
 */
interface ActivityRepository {

    /**
     * Observa todas as atividades ordenadas alfabeticamente por `description ASC`.
     */
    fun observeAllActivities(): Flow<List<ActivityItem>>

    /**
     * Busca atividades por termo na descrição (case-insensitive).
     */
    fun searchActivities(query: String): Flow<List<ActivityItem>>

    /**
     * Busca uma atividade pelo identificador local (`null` se não encontrada).
     */
    suspend fun getActivityById(id: Long): ActivityItem?

    /**
     * Valida campos obrigatórios (`description` não vazia, `unitPriceCents >= 0L`)
     * e insere (`id == 0L`) ou atualiza (`id > 0L`) a atividade.
     *
     * @throws DomainException.ValidationException se a descrição estiver vazia ou o preço for negativo.
     */
    suspend fun upsertActivity(activity: ActivityItem): ActivityItem

    /**
     * Remove uma atividade do catálogo. Serviços já emitidos permanecem intactos via snapshot em `service_items`
     * (`ON DELETE SET NULL` na FK `activity_id`).
     */
    suspend fun deleteActivity(id: Long)
}
