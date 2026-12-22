package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.data.local.dao.ActivityDao
import com.michaelhrq.geradorextrato.data.local.dao.ClientDao
import com.michaelhrq.geradorextrato.data.local.dao.CompanyProfileDao
import com.michaelhrq.geradorextrato.data.local.dao.ServiceDao
import com.michaelhrq.geradorextrato.data.local.entity.ActivityEntity
import com.michaelhrq.geradorextrato.data.local.entity.ClientEntity
import com.michaelhrq.geradorextrato.data.local.entity.CompanyProfileEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceItemEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceWithItems
import com.michaelhrq.geradorextrato.data.repository.RoomServiceRepository
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceItemDraft
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomServiceRepositoryTest {

    @Test
    fun createService_sanitizesMissingOrNonPositiveActivityIdToNull() = runTest {
        val serviceDao = FakeServiceDao()
        val repo = RoomServiceRepository(
            serviceDao = serviceDao,
            clientDao = FakeClientDao(
                ClientEntity(
                    id = 1L, name = "Maria", taxId = "529.982.247-25",
                    phone = "92991602490", location = "Manaus",
                    createdAtEpochMillis = 1L, updatedAtEpochMillis = 1L
                )
            ),
            companyProfileDao = FakeCompanyProfileDao(
                CompanyProfileEntity(
                    id = 1, companyName = "Silvestre", cnpj = "68.989.057/0001-07",
                    address = "Rua A", city = "Manaus", cep = "69021-530",
                    agency = "0001", checkingAccount = "12345-6", bankName = "Banco X",
                    pixKey = "68989057000107", phone = "92991602490", logoPath = "/legacy/company_logo/logo.png",
                    updatedAtEpochMillis = 1L
                )
            ),
            activityDao = FakeActivityDao(
                mapOf(
                    10L to ActivityEntity(
                        id = 10L, description = "Higienização", unitPriceCents = 15000L,
                        createdAtEpochMillis = 1L, updatedAtEpochMillis = 1L
                    )
                )
            ),
            nowMillis = { 1000L }
        )

        val saved = repo.createService(
            ServiceDraft(
                clientId = 1L,
                items = listOf(
                    ServiceItemDraft(activityId = 10L, description = "Higienização", unitPriceCents = 15000L, quantity = 1),
                    ServiceItemDraft(activityId = 999L, description = "Item excluído", unitPriceCents = 5000L, quantity = 2),
                    ServiceItemDraft(activityId = 0L, description = "Item zero", unitPriceCents = 1000L, quantity = 1),
                    ServiceItemDraft(activityId = -3L, description = "Item negativo", unitPriceCents = 2000L, quantity = 1)
                ),
                documentType = DocumentType.RECIBO,
                serviceDate = LocalDate.of(2026, 12, 21),
                notes = null
            )
        )

        assertEquals(4, saved.items.size)
        assertEquals(10L, saved.items[0].activityId)
        assertNull(saved.items[1].activityId)
        assertEquals("Item excluído", saved.items[1].description)
        assertEquals(10000L, saved.items[1].lineTotalCents)
        assertNull(saved.items[2].activityId)
        assertNull(saved.items[3].activityId)
        assertEquals(28000L, saved.totalAmountCents)
        assertNull(saved.companySnapshot.logoPath)
    }

    private class FakeServiceDao : ServiceDao() {
        private val services = linkedMapOf<Long, ServiceWithItems>()
        private var nextId = 1L

        override suspend fun insertService(service: ServiceEntity): Long {
            val id = nextId++
            services[id] = ServiceWithItems(service.copy(id = id), emptyList())
            return id
        }

        override suspend fun insertItems(items: List<ServiceItemEntity>) {
            val serviceId = items.firstOrNull()?.serviceId ?: return
            val existing = services[serviceId] ?: return
            services[serviceId] = existing.copy(items = items)
        }

        override fun observeHistory(): Flow<List<ServiceWithItems>> = emptyFlow()
        override suspend fun getById(id: Long): ServiceWithItems? = services[id]
        override suspend fun updatePdfPath(id: Long, pdfFilePath: String): Int = 0
        override suspend fun deleteById(id: Long): Int = 0
        override fun observeReceiptsSumByDate(referenceDateIso: String): Flow<Long> = emptyFlow()
        override fun observeReceiptsCountByDate(referenceDateIso: String): Flow<Int> = emptyFlow()
        override fun observeReceiptsSumByRange(monthStartIso: String, monthEndIso: String): Flow<Long> = emptyFlow()
        override fun observeReceiptsCountByRange(monthStartIso: String, monthEndIso: String): Flow<Int> = emptyFlow()
    }

    private class FakeClientDao(private val client: ClientEntity?) : ClientDao {
        override fun observeAll(): Flow<List<ClientEntity>> = emptyFlow()
        override fun search(escapedQuery: String): Flow<List<ClientEntity>> = emptyFlow()
        override suspend fun getById(id: Long): ClientEntity? = client?.takeIf { it.id == id }
        override suspend fun insert(entity: ClientEntity): Long = entity.id
        override suspend fun update(entity: ClientEntity): Int = 1
        override suspend fun deleteById(id: Long): Int = 1
    }

    private class FakeCompanyProfileDao(private val profile: CompanyProfileEntity?) : CompanyProfileDao {
        override fun observe(): Flow<CompanyProfileEntity?> = emptyFlow()
        override suspend fun get(): CompanyProfileEntity? = profile
        override suspend fun upsert(entity: CompanyProfileEntity) = Unit
    }

    private class FakeActivityDao(private val activities: Map<Long, ActivityEntity>) : ActivityDao {
        override fun observeAll(): Flow<List<ActivityEntity>> = emptyFlow()
        override fun search(escapedQuery: String): Flow<List<ActivityEntity>> = emptyFlow()
        override suspend fun getById(id: Long): ActivityEntity? = activities[id]
        override suspend fun insert(entity: ActivityEntity): Long = entity.id
        override suspend fun update(entity: ActivityEntity): Int = 1
        override suspend fun deleteById(id: Long): Int = 1
    }
}
