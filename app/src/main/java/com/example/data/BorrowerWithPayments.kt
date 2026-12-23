package com.example.data

import androidx.room.Embedded
import androidx.room.Relation

data class BorrowerWithPayments(
    @Embedded val borrower: BorrowerEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "borrowerId",
    )
    val payments: List<PaymentEntity>,
)
