package com.michaelhrq.geradorextrato.data.repository

import com.michaelhrq.geradorextrato.data.local.dao.ActivityDao
import com.michaelhrq.geradorextrato.data.local.dao.ClientDao
import com.michaelhrq.geradorextrato.data.local.dao.CompanyProfileDao
import com.michaelhrq.geradorextrato.data.local.dao.ServiceDao
import com.michaelhrq.geradorextrato.data.local.entity.ServiceEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceItemEntity
import com.michaelhrq.geradorextrato.data.validation.ServiceDraftValidator
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.DashboardSummary
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class RoomServiceRepository(
    private val serviceDao: ServiceDao,
    private val clientDao: ClientDao,
    private val companyProfileDao: CompanyProfileDao,
    private val activityDao: ActivityDao,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ServiceRepository {

    override fun observeServiceHistory(): Flow<List<ServiceRecord>> =
        serviceDao.observeHistory().map { list -> list.map { it.toDomain() } }

    override fun observeDashboardSummary(referenceDate: LocalDate): Flow<DashboardSummary> {
        val day = referenceDate.toString()
        val start = referenceDate.withDayOfMonth(1).toString()
        val end = referenceDate.withDayOfMonth(referenceDate.lengthOfMonth()).toString()
        return combine(
            serviceDao.observeReceiptsSumByDate(day),
            serviceDao.observeReceiptsSumByRange(start, end),
            serviceDao.observeReceiptsCountByDate(day),
            serviceDao.observeReceiptsCountByRange(start, end)
        ) { daySum, monthSum, dayCount, monthCount ->
            DashboardSummary(referenceDate, daySum, monthSum, dayCount, monthCount)
        }
    }

    override suspend fun getDashboardSummary(referenceDate: LocalDate): DashboardSummary =
        observeDashboardSummary(referenceDate).first()

    override suspend fun getServiceById(id: Long): ServiceRecord? = serviceDao.getById(id)?.toDomain()

    override suspend fun createService(draft: ServiceDraft): ServiceRecord {
        val validated = ServiceDraftValidator.validate(draft)
        val valid = validated.draft

        val client = clientDao.getById(valid.clientId)
            ?: throw DomainException.ValidationException(mapOf("clientId" to "Cliente não encontrado."))
        val profile = companyProfileDao.get() ?: throw DomainException.CompanyProfileNotConfiguredException()

        val entity = ServiceEntity(
            documentType = valid.documentType.name,
            serviceDate = valid.serviceDate.toString(),
            notes = valid.notes,
            clientId = client.id,
            companyName = profile.companyName, companyCnpj = profile.cnpj,
            companyAddress = profile.address, companyCity = profile.city, companyCep = profile.cep,
            companyAgency = profile.agency, companyCheckingAccount = profile.checkingAccount,
            companyBankName = profile.bankName, companyPixKey = profile.pixKey,
            companyPhone = profile.phone, companyLogoPath = profile.logoPath,
            clientName = client.name, clientTaxId = client.taxId,
            clientPhone = client.phone, clientLocation = client.location,
            totalAmountCents = validated.totalAmountCents,
            pdfFilePath = null,
            createdAtEpochMillis = nowMillis()
        )
        val items = valid.items.mapIndexed { index, item ->
            val resolvedActivityId = item.activityId
                ?.takeIf { it > 0L && activityDao.getById(it) != null }
            ServiceItemEntity(
                serviceId = 0L, // preenchido pelo DAO dentro da transação
                activityId = resolvedActivityId,
                position = index,
                description = item.description,
                quantity = item.quantity,
                unitPriceCents = item.unitPriceCents,
                lineTotalCents = Math.multiplyExact(item.quantity.toLong(), item.unitPriceCents)
            )
        }
        val id = serviceDao.insertServiceWithItems(entity, items)
        return serviceDao.getById(id)?.toDomain()
            ?: throw DomainException.EntityNotFoundException("Serviço", id)
    }

    override suspend fun updateGeneratedPdfPath(serviceId: Long, pdfFilePath: String) {
        require(pdfFilePath.isNotBlank()) { "pdfFilePath vazio" }
        if (serviceDao.updatePdfPath(serviceId, pdfFilePath) == 0) {
            throw DomainException.EntityNotFoundException("Serviço", serviceId)
        }
    }

    override suspend fun deleteService(id: Long) {
        if (serviceDao.deleteById(id) == 0) throw DomainException.EntityNotFoundException("Serviço", id)
    }
}