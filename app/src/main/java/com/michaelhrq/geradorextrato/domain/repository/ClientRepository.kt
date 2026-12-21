package com.michaelhrq.geradorextrato.domain.repository

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.Client
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência para o cadastro de Clientes.
 */
interface ClientRepository {

    /**
     * Observa todos os clientes ordenados alfabeticamente por `name ASC`.
     */
    fun observeAllClients(): Flow<List<Client>>

    /**
     * Busca clientes filtrando por nome ou CPF/CNPJ (case-insensitive).
     */
    fun searchClients(query: String): Flow<List<Client>>

    /**
     * Busca um cliente pelo identificador local (`null` se não encontrado).
     */
    suspend fun getClientById(id: Long): Client?

    /**
     * Valida campos obrigatórios (`name`, `taxId`, `phone`, `location`) e insere (`id == 0L`)
     * ou atualiza (`id > 0L`) o cliente.
     *
     * @throws DomainException.ValidationException se houver campo obrigatório vazio ou CPF/CNPJ inválido.
     */
    suspend fun upsertClient(client: Client): Client

    /**
     * Remove um cliente do catálogo. Serviços históricos permanecem íntegros via `ClientSnapshot`
     * (`ON DELETE SET NULL` na FK `client_id`).
     */
    suspend fun deleteClient(id: Long)
}
