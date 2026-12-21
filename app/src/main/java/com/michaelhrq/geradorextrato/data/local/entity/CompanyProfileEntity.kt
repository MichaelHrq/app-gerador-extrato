package com.michaelhrq.geradorextrato.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Perfil único da empresa (singleton: `id` sempre = [SINGLETON_ID]). */
@Entity(tableName = "company_profile")
data class CompanyProfileEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "company_name") val companyName: String,
    @ColumnInfo(name = "cnpj") val cnpj: String,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "city") val city: String,
    @ColumnInfo(name = "cep") val cep: String,
    @ColumnInfo(name = "agency") val agency: String,
    @ColumnInfo(name = "checking_account") val checkingAccount: String,
    @ColumnInfo(name = "bank_name") val bankName: String,
    @ColumnInfo(name = "pix_key") val pixKey: String,
    @ColumnInfo(name = "phone") val phone: String,
    @ColumnInfo(name = "logo_path") val logoPath: String?,
    @ColumnInfo(name = "updated_at_epoch_millis") val updatedAtEpochMillis: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}