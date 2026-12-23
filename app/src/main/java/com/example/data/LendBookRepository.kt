package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val label: String,
)

object SupportedCurrencies {
    val all = listOf(
        CurrencyOption("INR", "₹", "Indian Rupee"),
        CurrencyOption("USD", "$", "US Dollar"),
        CurrencyOption("EUR", "€", "Euro"),
        CurrencyOption("GBP", "£", "British Pound"),
        CurrencyOption("AED", "AED ", "UAE Dirham"),
    )

    fun fromCode(code: String): CurrencyOption {
        return all.firstOrNull { it.code == code } ?: all.first()
    }
}

data class ReminderSettings(
    val enabled: Boolean = false,
    val daysBeforeDue: Int = 7,
)

class LendBookRepository(
    private val dao: LendBookDao,
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _currency = MutableStateFlow(
        SupportedCurrencies.fromCode(prefs.getString(KEY_CURRENCY, "INR") ?: "INR")
    )
    val currency: StateFlow<CurrencyOption> = _currency.asStateFlow()

    private val _reminderSettings = MutableStateFlow(
        ReminderSettings(
            enabled = prefs.getBoolean(KEY_REMINDERS_ENABLED, false),
            daysBeforeDue = prefs.getInt(KEY_REMINDER_DAYS_BEFORE, 7),
        )
    )
    val reminderSettings: StateFlow<ReminderSettings> = _reminderSettings.asStateFlow()

    fun observeAllBorrowers(): Flow<List<BorrowerWithPayments>> =
        dao.observeAllBorrowersWithPayments()

    fun observeBorrower(borrowerId: Long): Flow<BorrowerWithPayments?> =
        dao.observeBorrowerWithPayments(borrowerId)

    suspend fun getAllBorrowersSnapshot(): List<BorrowerWithPayments> =
        dao.getAllBorrowersWithPaymentsOnce()

    suspend fun saveBorrower(borrower: BorrowerEntity): Long {
        return if (borrower.id == 0L) {
            dao.insertBorrower(borrower)
        } else {
            dao.updateBorrower(borrower)
            borrower.id
        }
    }

    suspend fun deleteBorrower(borrowerId: Long) {
        dao.deleteBorrowerById(borrowerId)
    }

    suspend fun recordPayment(payment: PaymentEntity): Long {
        return dao.insertPayment(payment)
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        dao.deletePayment(payment)
    }

    fun setCurrency(option: CurrencyOption) {
        prefs.edit().putString(KEY_CURRENCY, option.code).apply()
        _currency.value = option
    }

    fun setRemindersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDERS_ENABLED, enabled).apply()
        _reminderSettings.value = _reminderSettings.value.copy(enabled = enabled)
    }

    fun setReminderDaysBefore(days: Int) {
        prefs.edit().putInt(KEY_REMINDER_DAYS_BEFORE, days).apply()
        _reminderSettings.value = _reminderSettings.value.copy(daysBeforeDue = days)
    }

    companion object {
        const val PREFS_NAME = "lendbook_prefs"
        const val KEY_CURRENCY = "currency_code"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDER_DAYS_BEFORE = "reminder_days_before"
    }
}
