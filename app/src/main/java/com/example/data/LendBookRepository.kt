package com.example.data

import android.content.Context
import com.example.domain.LoanCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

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

    suspend fun seedDemoDataIfEmpty() {
        if (prefs.getBoolean(KEY_DEMO_SEEDED, false)) return
        if (dao.getAllBorrowersWithPaymentsOnce().isNotEmpty()) {
            prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()
            return
        }

        fun daysAgo(days: Int): Long {
            return Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -days)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        // Lent out (Receivable)
        val rameshKey = LoanCalculator.computeContactKey("Ramesh Kumar", "9876543210")
        val rameshLoan1 = dao.insertBorrower(
            BorrowerEntity(
                name = "Ramesh Kumar",
                phone = "9876543210",
                principalAmount = 100_000.0,
                annualInterestRate = 18.0,
                interestType = "SIMPLE",
                interestMode = "FIXED",
                contactKey = rameshKey,
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = daysAgo(120),
                notes = "Shop inventory expansion",
            )
        )
        dao.insertPayment(
            PaymentEntity(
                borrowerId = rameshLoan1,
                amount = 25_000.0,
                paymentDateMillis = daysAgo(45),
                note = "UPI transfer",
            )
        )

        val rameshLoan2 = dao.insertBorrower(
            BorrowerEntity(
                name = "Ramesh Kumar",
                phone = "9876543210",
                principalAmount = 50_000.0,
                annualInterestRate = 15.0,
                interestType = "SIMPLE",
                interestMode = "REDUCING",
                contactKey = rameshKey,
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = daysAgo(355),
                notes = "Short-term working capital",
            )
        )
        dao.insertPayment(
            PaymentEntity(
                borrowerId = rameshLoan2,
                amount = 10_000.0,
                paymentDateMillis = daysAgo(180),
                note = "Cash partial",
            )
        )

        val anilId = dao.insertBorrower(
            BorrowerEntity(
                name = "Anil Verma",
                phone = "9820112233",
                principalAmount = 150_000.0,
                annualInterestRate = 18.0,
                interestType = "SIMPLE",
                interestMode = "FIXED",
                contactKey = LoanCalculator.computeContactKey("Anil Verma", "9820112233"),
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = daysAgo(373),
                notes = "Vehicle down payment",
            )
        )
        dao.insertPayment(
            PaymentEntity(
                borrowerId = anilId,
                amount = 40_000.0,
                paymentDateMillis = daysAgo(150),
                note = "Cash at shop",
            )
        )

        dao.insertBorrower(
            BorrowerEntity(
                name = "Priya Nair",
                phone = "9845098765",
                principalAmount = 50_000.0,
                annualInterestRate = 16.0,
                interestType = "COMPOUND",
                interestMode = "FIXED",
                contactKey = LoanCalculator.computeContactKey("Priya Nair", "9845098765"),
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = daysAgo(60),
                notes = "Home renovation",
            )
        )

        // Borrowed (Payable)
        val sureshId = dao.insertBorrower(
            BorrowerEntity(
                name = "Suresh Rao",
                phone = "9811122334",
                principalAmount = 150_000.0,
                annualInterestRate = 12.0,
                interestType = "SIMPLE",
                interestMode = "FIXED",
                contactKey = LoanCalculator.computeContactKey("Suresh Rao", "9811122334"),
                direction = "BORROWED",
                tenureMonths = 12,
                startDateMillis = daysAgo(150),
                notes = "Capital borrowed at 12%",
            )
        )
        dao.insertPayment(
            PaymentEntity(
                borrowerId = sureshId,
                amount = 30_000.0,
                paymentDateMillis = daysAgo(60),
                note = "Bank transfer",
            )
        )

        dao.insertBorrower(
            BorrowerEntity(
                name = "Kavita Desai",
                phone = "9898011223",
                principalAmount = 100_000.0,
                annualInterestRate = 10.0,
                interestType = "SIMPLE",
                interestMode = "FIXED",
                contactKey = LoanCalculator.computeContactKey("Kavita Desai", "9898011223"),
                direction = "BORROWED",
                tenureMonths = 12,
                startDateMillis = daysAgo(90),
                notes = "Family loan at 10%",
            )
        )

        prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()
    }

    companion object {
        const val PREFS_NAME = "lendbook_prefs"
        const val KEY_CURRENCY = "currency_code"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDER_DAYS_BEFORE = "reminder_days_before"
        const val KEY_DEMO_SEEDED = "demo_data_seeded_v1"
    }
}
