package com.michaelhrq.geradorextrato.data.repository

import com.michaelhrq.geradorextrato.data.local.dao.CompanyProfileDao
import com.michaelhrq.geradorextrato.data.validation.CompanyProfileValidator
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCompanyProfileRepository(
    private val dao: CompanyProfileDao,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : CompanyProfileRepository {

    override fun observeProfile(): Flow<CompanyProfile?> = dao.observe().map { it?.toDomain() }

    override suspend fun getProfile(): CompanyProfile? = dao.get()?.toDomain()

    override suspend fun upsertProfile(profile: CompanyProfile): CompanyProfile {
        val valid = CompanyProfileValidator.validate(profile)
        val entity = valid.toEntity(nowMillis())
        dao.upsert(entity)
        return entity.toDomain()
    }
}