package com.michaelhrq.geradorextrato.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Serviço emitido (orçamento/recibo) com snapshots imutáveis de empresa e cliente. */
@Entity(
    tableName = "services",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["id"],
            childColumns = ["client_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["document_type", "service_date"]),
        Index(value = ["service_date", "created_at_epoch_millis"]),
        Index(value = ["client_id"])
    ]
)
data class ServiceEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "document_type") val documentType: String,
    @ColumnInfo(name = "service_date") val serviceDate: String,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "client_id") val clientId: Long?,
    @ColumnInfo(name = "company_name") val companyName: String,
    @ColumnInfo(name = "company_cnpj") val companyCnpj: String,
    @ColumnInfo(name = "company_address") val companyAddress: String,
    @ColumnInfo(name = "company_city") val companyCity: String,
    @ColumnInfo(name = "company_cep") val companyCep: String,
    @ColumnInfo(name = "company_agency") val companyAgency: String,
    @ColumnInfo(name = "company_checking_account") val companyCheckingAccount: String,
    @ColumnInfo(name = "company_bank_name") val companyBankName: String,
    @ColumnInfo(name = "company_pix_key") val companyPixKey: String,
    @ColumnInfo(name = "company_phone") val companyPhone: String,
    @ColumnInfo(name = "company_logo_path") val companyLogoPath: String?,
    @ColumnInfo(name = "client_name") val clientName: String,
    @ColumnInfo(name = "client_tax_id") val clientTaxId: String,
    @ColumnInfo(name = "client_phone") val clientPhone: String,
    @ColumnInfo(name = "client_location") val clientLocation: String,
    @ColumnInfo(name = "total_amount_cents") val totalAmountCents: Long,
    @ColumnInfo(name = "pdf_file_path") val pdfFilePath: String?,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long
)