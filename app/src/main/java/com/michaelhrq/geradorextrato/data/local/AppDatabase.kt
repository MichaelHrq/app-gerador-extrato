package com.michaelhrq.geradorextrato.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.michaelhrq.geradorextrato.data.local.dao.ActivityDao
import com.michaelhrq.geradorextrato.data.local.dao.ClientDao
import com.michaelhrq.geradorextrato.data.local.dao.CompanyProfileDao
import com.michaelhrq.geradorextrato.data.local.dao.ServiceDao
import com.michaelhrq.geradorextrato.data.local.entity.ActivityEntity
import com.michaelhrq.geradorextrato.data.local.entity.ClientEntity
import com.michaelhrq.geradorextrato.data.local.entity.CompanyProfileEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceEntity
import com.michaelhrq.geradorextrato.data.local.entity.ServiceItemEntity

@Database(
    entities = [
        CompanyProfileEntity::class,
        ClientEntity::class,
        ActivityEntity::class,
        ServiceEntity::class,
        ServiceItemEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun companyProfileDao(): CompanyProfileDao
    abstract fun clientDao(): ClientDao
    abstract fun activityDao(): ActivityDao
    abstract fun serviceDao(): ServiceDao

    companion object {
        const val DATABASE_NAME = "gerador_extrato.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
    }
}