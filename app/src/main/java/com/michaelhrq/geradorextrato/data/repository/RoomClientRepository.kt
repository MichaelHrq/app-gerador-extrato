package com.michaelhrq.geradorextrato.data.repository

import com.michaelhrq.geradorextrato.data.local.dao.ClientDao
import com.michaelhrq.geradorextrato.data.local.entity.ClientEntity
import com.michaelhrq.geradorextrato.data.validation.ClientValidator
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomClientRepository(
    private val dao: ClientDao,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ClientRepository {

    override fun observeAllClients(): Flow<List<Client>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun searchClients(query: String): Flow<List<Client>> =
        if (query.isBlank()) observeAllClients()
        else dao.search(escapeLike(query)).map { list -> list.map { it.toDomain() } }

    override suspend fun getClientById(id: Long): Client? = dao.getById(id)?.toDomain()

    override suspend fun upsertClient(client: Client): Client {
        val valid = ClientValidator.validate(client)
        val now = nowMillis()
        if (valid.id == 0L) {
            val entity = ClientEntity(
                name = valid.name, taxId = valid.taxId, phone = valid.phone,
                location = valid.location, createdAtEpochMillis = now, updatedAtEpochMillis = now
            )
            return entity.copy(id = dao.insert(entity)).toDomain()
        }
        val existing = dao.getById(valid.id) ?: throw DomainException.EntityNotFoundException("Cliente", valid.id)
        val updated = existing.copy(
            name = valid.name, taxId = valid.taxId, phone = valid.phone,
            location = valid.location, updatedAtEpochMillis = now
        )
        dao.update(updated)
        return updated.toDomain()
    }

    override suspend fun deleteClient(id: Long) {
        // Serviços já emitidos mantêm snapshot; a FK faz SET NULL em client_id.
        if (dao.deleteById(id) == 0) throw DomainException.EntityNotFoundException("Cliente", id)
    }
}