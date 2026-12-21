package com.michaelhrq.geradorextrato.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.michaelhrq.geradorextrato.data.local.entity.ActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities ORDER BY description COLLATE NOCASE ASC, id ASC")
    fun observeAll(): Flow<List<ActivityEntity>>

    @Query(
        "SELECT * FROM activities WHERE description LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "ORDER BY description COLLATE NOCASE ASC, id ASC"
    )
    fun search(escapedQuery: String): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun getById(id: Long): ActivityEntity?

    @Insert
    suspend fun insert(entity: ActivityEntity): Long

    @Update
    suspend fun update(entity: ActivityEntity): Int

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}