package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "borrowers")
data class BorrowerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String = "",
    val principalAmount: Double,
    val annualInterestRate: Double,
    val interestType: String = "SIMPLE",
    val interestMode: String = "FIXED",
    val contactKey: String = "",
    val direction: String = "LENT",
    val tenureMonths: Int,
    val startDateMillis: Long,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)
