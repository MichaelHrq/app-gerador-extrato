package com.michaelhrq.geradorextrato.data.repository

import com.michaelhrq.geradorextrato.data.local.entity.ActivityEntity
import com.michaelhrq.geradorextrato.data.local.entity.ClientEntity
import com.michaelhrq.geradorextrato.data.local.entity.CompanyProfileEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceWithItems
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.ClientSnapshot
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.CompanySnapshot
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceItem
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import java.time.LocalDate

internal fun CompanyProfileEntity.toDomain() = CompanyProfile(
    companyName = companyName, cnpj = cnpj, address = address, city = city, cep = cep,
    agency = agency, checkingAccount = checkingAccount, bankName = bankName,
    pixKey = pixKey, phone = phone, logoPath = logoPath, updatedAtEpochMillis = updatedAtEpochMillis
)

internal fun CompanyProfile.toEntity(nowMillis: Long) = CompanyProfileEntity(
    id = CompanyProfileEntity.SINGLETON_ID,
    companyName = companyName, cnpj = cnpj, address = address, city = city, cep = cep,
    agency = agency, checkingAccount = checkingAccount, bankName = bankName,
    pixKey = pixKey, phone = phone, logoPath = logoPath, updatedAtEpochMillis = nowMillis
)

internal fun CompanyProfile.toSnapshot() = CompanySnapshot(
    companyName = companyName, cnpj = cnpj, address = address, city = city, cep = cep,
    agency = agency, checkingAccount = checkingAccount, bankName = bankName,
    pixKey = pixKey, phone = phone, logoPath = logoPath
)

internal fun ClientEntity.toDomain() = Client(
    id = id, name = name, taxId = taxId, phone = phone, location = location,
    createdAtEpochMillis = createdAtEpochMillis, updatedAtEpochMillis = updatedAtEpochMillis
)

internal fun ActivityEntity.toDomain() = ActivityItem(
    id = id, description = description, unitPriceCents = unitPriceCents,
    createdAtEpochMillis = createdAtEpochMillis, updatedAtEpochMillis = updatedAtEpochMillis
)

internal fun ServiceWithItems.toDomain(): ServiceRecord {
    val s = service
    return ServiceRecord(
        id = s.id,
        documentType = DocumentType.valueOf(s.documentType),
        serviceDate = LocalDate.parse(s.serviceDate),
        notes = s.notes,
        companySnapshot = CompanySnapshot(
            companyName = s.companyName, cnpj = s.companyCnpj, address = s.companyAddress,
            city = s.companyCity, cep = s.companyCep, agency = s.companyAgency,
            checkingAccount = s.companyCheckingAccount, bankName = s.companyBankName,
            pixKey = s.companyPixKey, phone = s.companyPhone, logoPath = s.companyLogoPath
        ),
        clientSnapshot = ClientSnapshot(
            clientId = s.clientId, name = s.clientName, taxId = s.clientTaxId,
            phone = s.clientPhone, location = s.clientLocation
        ),
        items = items.sortedBy { it.position }.map {
            ServiceItem(
                id = it.id, serviceId = it.serviceId, activityId = it.activityId,
                position = it.position, description = it.description, quantity = it.quantity,
                unitPriceCents = it.unitPriceCents, lineTotalCents = it.lineTotalCents
            )
        },
        totalAmountCents = s.totalAmountCents,
        pdfFilePath = s.pdfFilePath,
        createdAtEpochMillis = s.createdAtEpochMillis
    )
}

/** Escapa `%`, `_` e `\` para uso em `LIKE ... ESCAPE '\'`. */
internal fun escapeLike(query: String): String =
    query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")