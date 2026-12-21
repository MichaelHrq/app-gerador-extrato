package com.michaelhrq.geradorextrato.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "service_items",
    foreignKeys = [
        ForeignKey(
            entity = ServiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["service_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activity_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["service_id", "position"]),
        Index(value = ["activity_id"])
    ]
)
data class ServiceItemEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "service_id") val serviceId: Long,
    @ColumnInfo(name = "activity_id") val activityId: Long?,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "quantity") val quantity: Int,
    @ColumnInfo(name = "unit_price_cents") val unitPriceCents: Long,
    @ColumnInfo(name = "line_total_cents") val lineTotalCents: Long
)

/** Relação Room: serviço + itens. */
data class ServiceWithItems(
    @Embedded val service: ServiceEntity,
    @Relation(parentColumn = "id", entityColumn = "service_id")
    val items: List<ServiceItemEntity>
)