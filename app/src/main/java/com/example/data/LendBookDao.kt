package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LendBookDao {
    @Transaction
    @Query("SELECT * FROM borrowers ORDER BY name COLLATE NOCASE ASC")
    fun observeAllBorrowersWithPayments(): Flow<List<BorrowerWithPayments>>

    @Transaction
    @Query("SELECT * FROM borrowers WHERE id = :borrowerId LIMIT 1")
    fun observeBorrowerWithPayments(borrowerId: Long): Flow<BorrowerWithPayments?>

    @Transaction
    @Query("SELECT * FROM borrowers ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllBorrowersWithPaymentsOnce(): List<BorrowerWithPayments>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBorrower(borrower: BorrowerEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBorrowerAbort(borrower: BorrowerEntity): Long

    @Update
    suspend fun updateBorrower(borrower: BorrowerEntity)

    @Query("DELETE FROM borrowers WHERE id = :borrowerId")
    suspend fun deleteBorrowerById(borrowerId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentAbort(payment: PaymentEntity): Long

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)

    @Query("DELETE FROM payments")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM borrowers")
    suspend fun deleteAllBorrowers()
}
