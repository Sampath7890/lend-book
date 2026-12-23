package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = BorrowerEntity::class,
            parentColumns = ["id"],
            childColumns = ["borrowerId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["borrowerId"])],
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val borrowerId: Long,
    val amount: Double,
    val paymentDateMillis: Long,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)
