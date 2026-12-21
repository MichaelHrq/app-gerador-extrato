package com.michaelhrq.geradorextrato.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.michaelhrq.geradorextrato.data.local.entity.ServiceEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceItemEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceWithItems
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ServiceDao {
    @Insert
    protected abstract suspend fun insertService(service: ServiceEntity): Long

    @Insert
    protected abstract suspend fun insertItems(items: List<ServiceItemEntity>)

    /** Grava serviço + itens de forma atômica. Retorna o id do serviço. */
    @Transaction
    open suspend fun insertServiceWithItems(
        service: ServiceEntity,
        items: List<ServiceItemEntity>
    ): Long {
        val serviceId = insertService(service)
        insertItems(items.map { it.copy(serviceId = serviceId) })
        return serviceId
    }

    @Transaction
    @Query(ServiceQueries.HISTORY)
    abstract fun observeHistory(): Flow<List<ServiceWithItems>>

    @Transaction
    @Query("SELECT * FROM services WHERE id = :id")
    abstract suspend fun getById(id: Long): ServiceWithItems?

    @Query("UPDATE services SET pdf_file_path = :pdfFilePath WHERE id = :id")
    abstract suspend fun updatePdfPath(id: Long, pdfFilePath: String): Int

    @Query("DELETE FROM services WHERE id = :id")
    abstract suspend fun deleteById(id: Long): Int

    @Query(ServiceQueries.SUM_RECEIPTS_BY_DATE)
    abstract fun observeReceiptsSumByDate(referenceDateIso: String): Flow<Long>

    @Query(ServiceQueries.COUNT_RECEIPTS_BY_DATE)
    abstract fun observeReceiptsCountByDate(referenceDateIso: String): Flow<Int>

    @Query(ServiceQueries.SUM_RECEIPTS_BY_RANGE)
    abstract fun observeReceiptsSumByRange(monthStartIso: String, monthEndIso: String): Flow<Long>

    @Query(ServiceQueries.COUNT_RECEIPTS_BY_RANGE)
    abstract fun observeReceiptsCountByRange(monthStartIso: String, monthEndIso: String): Flow<Int>
}