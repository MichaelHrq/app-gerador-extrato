package com.michaelhrq.geradorextrato.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.michaelhrq.geradorextrato.data.local.entity.ClientEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeAll(): Flow<List<ClientEntity>>

    @Query(
        "SELECT * FROM clients WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "OR tax_id LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "ORDER BY name COLLATE NOCASE ASC, id ASC"
    )
    fun search(escapedQuery: String): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients WHERE id = :id")
    suspend fun getById(id: Long): ClientEntity?

    @Insert
    suspend fun insert(entity: ClientEntity): Long

    @Update
    suspend fun update(entity: ClientEntity): Int

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}