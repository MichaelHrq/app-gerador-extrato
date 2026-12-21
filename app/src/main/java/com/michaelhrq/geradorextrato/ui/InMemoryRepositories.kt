package com.michaelhrq.geradorextrato.ui

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.ClientSnapshot
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.CompanySnapshot
import com.michaelhrq.geradorextrato.domain.model.DashboardSummary
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceItem
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.MAX_QUANTITY
import com.michaelhrq.geradorextrato.ui.components.MAX_UNIT_PRICE_CENTS
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Repositórios em memória usados como fallback local (branch #3 isolada, previews e testes de ViewModel).
 * Quando a Issue #2 for integrada, o `ServiceLoader` passa a entregar o contêiner Room real.
 */
class InMemoryCompanyProfileRepository(initial: CompanyProfile? = null) : CompanyProfileRepository {
    private val state = MutableStateFlow(initial)
    override fun observeProfile(): Flow<CompanyProfile?> = state
    override suspend fun getProfile(): CompanyProfile? = state.value
    override suspend fun upsertProfile(profile: CompanyProfile): CompanyProfile {
        val errors = FormValidators.validateProfile(profile)
        if (errors.isNotEmpty()) throw DomainException.ValidationException(errors)
        val saved = profile.copy(updatedAtEpochMillis = System.currentTimeMillis())
        state.value = saved
        return saved
    }
}

class InMemoryClientRepository : ClientRepository {
    private val state = MutableStateFlow<List<Client>>(emptyList())
    private var nextId = 1L
    val usedClientIds = mutableSetOf<Long>()

    override fun observeAllClients(): Flow<List<Client>> = state.map { list -> list.sortedBy { it.name.lowercase() } }
    override fun searchClients(query: String): Flow<List<Client>> = observeAllClients().map { list ->
        list.filter { it.name.contains(query, true) || it.taxId.contains(query, true) }
    }
    override suspend fun getClientById(id: Long): Client? = state.value.firstOrNull { it.id == id }
    override suspend fun upsertClient(client: Client): Client {
        val errors = FormValidators.validateClient(client)
        if (errors.isNotEmpty()) throw DomainException.ValidationException(errors)
        val now = System.currentTimeMillis()
        val saved = if (client.id <= 0L) client.copy(id = nextId++, createdAtEpochMillis = now, updatedAtEpochMillis = now)
        else client.copy(updatedAtEpochMillis = now)
        state.value = state.value.filterNot { it.id == saved.id } + saved
        return saved
    }
    override suspend fun deleteClient(id: Long) {
        if (id in usedClientIds) throw DomainException.EntityInUseException("Cliente", id)
        state.value = state.value.filterNot { it.id == id }
    }
}

class InMemoryActivityRepository : ActivityRepository {
    private val state = MutableStateFlow<List<ActivityItem>>(emptyList())
    private var nextId = 1L

    override fun observeAllActivities(): Flow<List<ActivityItem>> = state.map { list -> list.sortedBy { it.description.lowercase() } }
    override fun searchActivities(query: String): Flow<List<ActivityItem>> = observeAllActivities().map { list ->
        list.filter { it.description.contains(query, true) }
    }
    override suspend fun getActivityById(id: Long): ActivityItem? = state.value.firstOrNull { it.id == id }
    override suspend fun upsertActivity(activity: ActivityItem): ActivityItem {
        val errors = FormValidators.validateActivity(activity)
        if (errors.isNotEmpty()) throw DomainException.ValidationException(errors)
        val now = System.currentTimeMillis()
        val saved = if (activity.id <= 0L) activity.copy(id = nextId++, createdAtEpochMillis = now, updatedAtEpochMillis = now)
        else activity.copy(updatedAtEpochMillis = now)
        state.value = state.value.filterNot { it.id == saved.id } + saved
        return saved
    }
    override suspend fun deleteActivity(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }
}

class InMemoryServiceRepository(
    private val profiles: CompanyProfileRepository,
    private val clients: ClientRepository,
    private val clientRepo: InMemoryClientRepository? = null
) : ServiceRepository {
    private val state = MutableStateFlow<List<ServiceRecord>>(emptyList())
    private var nextId = 1L

    override fun observeServiceHistory(): Flow<List<ServiceRecord>> = state.map { list ->
        list.sortedWith(
            compareByDescending<ServiceRecord> { it.serviceDate }
                .thenByDescending { it.createdAtEpochMillis }
                .thenByDescending { it.id }
        )
    }

    override fun observeDashboardSummary(referenceDate: LocalDate): Flow<DashboardSummary> =
        state.map { summarize(it, referenceDate) }

    override suspend fun getDashboardSummary(referenceDate: LocalDate): DashboardSummary =
        summarize(state.value, referenceDate)

    private fun summarize(list: List<ServiceRecord>, ref: LocalDate): DashboardSummary {
        val receipts = list.filter { it.documentType.countsAsRevenue }
        val today = receipts.filter { it.serviceDate == ref }
        val month = receipts.filter { it.serviceDate.year == ref.year && it.serviceDate.month == ref.month }
        return DashboardSummary(ref, today.sumOf { it.totalAmountCents }, month.sumOf { it.totalAmountCents }, today.size, month.size)
    }

    override suspend fun getServiceById(id: Long): ServiceRecord? = state.value.firstOrNull { it.id == id }

    override suspend fun createService(draft: ServiceDraft): ServiceRecord {
        val profile = profiles.getProfile() ?: throw DomainException.CompanyProfileNotConfiguredException()
        val errors = linkedMapOf<String, String>()
        val client = clients.getClientById(draft.clientId)
        if (client == null) errors["clientId"] = "Selecione um cliente."
        if (draft.items.isEmpty()) errors["items"] = "Adicione ao menos uma atividade."
        if (draft.items.any { it.quantity !in 1..MAX_QUANTITY || it.unitPriceCents !in 0..MAX_UNIT_PRICE_CENTS || it.description.isBlank() }) {
            errors["items"] = "Itens inválidos."
        }
        if (errors.isNotEmpty() || client == null) throw DomainException.ValidationException(errors)

        val id = nextId++
        val items = draft.items.mapIndexed { index, d ->
            ServiceItem(
                id = index + 1L, serviceId = id, activityId = d.activityId, position = index,
                description = d.description.trim(), quantity = d.quantity, unitPriceCents = d.unitPriceCents,
                lineTotalCents = Math.multiplyExact(d.quantity.toLong(), d.unitPriceCents)
            )
        }
        val record = ServiceRecord(
            id = id,
            documentType = draft.documentType,
            serviceDate = draft.serviceDate,
            notes = draft.notes?.trim()?.ifBlank { null },
            companySnapshot = CompanySnapshot(
                profile.companyName, profile.cnpj, profile.address, profile.city, profile.cep, profile.agency,
                profile.checkingAccount, profile.bankName, profile.pixKey, profile.phone, profile.logoPath
            ),
            clientSnapshot = ClientSnapshot(client.id, client.name, client.taxId, client.phone, client.location),
            items = items,
            totalAmountCents = items.fold(0L) { acc, i -> Math.addExact(acc, i.lineTotalCents) },
            createdAtEpochMillis = System.currentTimeMillis()
        )
        state.value = state.value + record
        clientRepo?.usedClientIds?.add(client.id)
        return record
    }

    override suspend fun updateGeneratedPdfPath(serviceId: Long, pdfFilePath: String) {
        state.value = state.value.map { if (it.id == serviceId) it.copy(pdfFilePath = pdfFilePath) else it }
    }

    override suspend fun deleteService(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }
}
