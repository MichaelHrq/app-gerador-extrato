package com.michaelhrq.geradorextrato.data.repository

import com.michaelhrq.geradorextrato.data.local.dao.ActivityDao
import com.michaelhrq.geradorextrato.data.local.entity.ActivityEntity
import com.michaelhrq.geradorextrato.data.validation.ActivityValidator
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomActivityRepository(
    private val dao: ActivityDao,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ActivityRepository {

    override fun observeAllActivities(): Flow<List<ActivityItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun searchActivities(query: String): Flow<List<ActivityItem>> =
        if (query.isBlank()) observeAllActivities()
        else dao.search(escapeLike(query)).map { list -> list.map { it.toDomain() } }

    override suspend fun getActivityById(id: Long): ActivityItem? = dao.getById(id)?.toDomain()

    override suspend fun upsertActivity(activity: ActivityItem): ActivityItem {
        val valid = ActivityValidator.validate(activity)
        val now = nowMillis()
        if (valid.id == 0L) {
            val entity = ActivityEntity(
                description = valid.description, unitPriceCents = valid.unitPriceCents,
                createdAtEpochMillis = now, updatedAtEpochMillis = now
            )
            return entity.copy(id = dao.insert(entity)).toDomain()
        }
        val existing = dao.getById(valid.id)
            ?: throw DomainException.EntityNotFoundException("Atividade", valid.id)
        val updated = existing.copy(
            description = valid.description, unitPriceCents = valid.unitPriceCents,
            updatedAtEpochMillis = now
        )
        dao.update(updated)
        return updated.toDomain()
    }

    override suspend fun deleteActivity(id: Long) {
        // Itens de serviços já emitidos mantêm snapshot; a FK faz SET NULL em activity_id.
        if (dao.deleteById(id) == 0) throw DomainException.EntityNotFoundException("Atividade", id)
    }
}