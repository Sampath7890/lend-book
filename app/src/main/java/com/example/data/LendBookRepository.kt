package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.domain.LoanCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import kotlin.math.abs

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
    private val database: LendBookDatabase = LendBookDatabase.getInstance(context),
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

    private val _lastBackupInfo = MutableStateFlow(loadLastBackupInfo())
    val lastBackupInfo: StateFlow<LastBackupInfo?> = _lastBackupInfo.asStateFlow()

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

    suspend fun buildBackupJson(appVersion: String): Pair<String, LastBackupInfo> {
        val records = dao.getAllBorrowersWithPaymentsOnce()
        val now = System.currentTimeMillis()
        val exportedAtIso = LendBookBackupManager.formatIsoUtc(now)
        val snapshot = BackupPreferencesSnapshot(
            currencyCode = _currency.value.code,
            remindersEnabled = _reminderSettings.value.enabled,
            reminderDaysBefore = _reminderSettings.value.daysBeforeDue,
            demoDataSeeded = prefs.getBoolean(KEY_DEMO_SEEDED, false),
        )
        val json = LendBookBackupManager.serializeBackup(
            records = records,
            preferences = snapshot,
            appVersion = appVersion,
            exportedAtMillis = now,
        )
        val info = LastBackupInfo(
            exportedAtIso = exportedAtIso,
            loanCount = records.size,
            paymentCount = records.sumOf { it.payments.size },
        )
        return json to info
    }

    fun recordBackupCompleted(info: LastBackupInfo) {
        prefs.edit()
            .putString(KEY_LAST_BACKUP_AT, info.exportedAtIso)
            .putInt(KEY_LAST_BACKUP_LOAN_COUNT, info.loanCount)
            .putInt(KEY_LAST_BACKUP_PAYMENT_COUNT, info.paymentCount)
            .apply()
        _lastBackupInfo.value = info
    }

    suspend fun mergeBackup(parsed: ParsedAndroidBackup): RestoreSummary {
        var addedLoans = 0
        var addedPayments = 0
        var matchedExistingLoans = 0
        var skippedDuplicatePayments = 0
        var skippedConflictingLoans = 0
        var skippedConflictingPayments = 0

        database.withTransaction {
            val existingRecords = dao.getAllBorrowersWithPaymentsOnce()
            val existingById = existingRecords.associateBy { it.borrower.id }
            val existingPaymentsById = HashMap<Long, PaymentEntity>()
            for (rec in existingRecords) {
                for (p in rec.payments) {
                    existingPaymentsById[p.id] = p
                }
            }

            for (backupRec in parsed.records) {
                val backupBorrower = backupRec.borrower
                val existing = existingById[backupBorrower.id]
                if (existing == null) {
                    dao.insertBorrowerAbort(backupBorrower)
                    addedLoans++
                    for (payment in backupRec.payments) {
                        if (existingPaymentsById.containsKey(payment.id)) {
                            skippedConflictingPayments++
                        } else {
                            dao.insertPaymentAbort(payment.copy(borrowerId = backupBorrower.id))
                            existingPaymentsById[payment.id] = payment
                            addedPayments++
                        }
                    }
                } else {
                    val isSameLoanIdentity =
                        existing.borrower.name.trim().equals(backupBorrower.name.trim(), ignoreCase = true) &&
                            existing.borrower.direction == backupBorrower.direction

                    if (!isSameLoanIdentity) {
                        // Preserve existing borrower and its payments untouched; do not attach mismatched loan's payments.
                        skippedConflictingLoans++
                        skippedConflictingPayments += backupRec.payments.size
                    } else {
                        matchedExistingLoans++
                        for (payment in backupRec.payments) {
                            val existingPayment = existingPaymentsById[payment.id]
                            if (existingPayment != null) {
                                if (paymentsMatch(existingPayment, payment)) {
                                    skippedDuplicatePayments++
                                } else {
                                    skippedConflictingPayments++
                                }
                            } else {
                                val toInsert = payment.copy(borrowerId = existing.borrower.id)
                                dao.insertPaymentAbort(toInsert)
                                existingPaymentsById[payment.id] = toInsert
                                addedPayments++
                            }
                        }
                    }
                }
            }
        }

        // Prevent demo data from overwriting or re-seeding after any restore (including empty backups).
        prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()

        val totalAfter = dao.getAllBorrowersWithPaymentsOnce()
        return RestoreSummary(
            mode = RestoreMode.MERGE,
            addedLoans = addedLoans,
            addedPayments = addedPayments,
            matchedExistingLoans = matchedExistingLoans,
            skippedDuplicatePayments = skippedDuplicatePayments,
            skippedConflictingLoans = skippedConflictingLoans,
            skippedConflictingPayments = skippedConflictingPayments,
            totalRestoredLoans = totalAfter.size,
            totalRestoredPayments = totalAfter.sumOf { it.payments.size },
        )
    }

    suspend fun replaceWithBackup(parsed: ParsedAndroidBackup): RestoreSummary {
        var addedLoans = 0
        var addedPayments = 0

        database.withTransaction {
            dao.deleteAllPayments()
            dao.deleteAllBorrowers()

            for (record in parsed.records) {
                dao.insertBorrowerAbort(record.borrower)
                addedLoans++
                for (payment in record.payments) {
                    dao.insertPaymentAbort(payment.copy(borrowerId = record.borrower.id))
                    addedPayments++
                }
            }
        }

        val restoredCurrency = SupportedCurrencies.fromCode(parsed.preferences.currencyCode)
        val restoredDays = parsed.preferences.reminderDaysBefore.coerceIn(1, 90)
        // Always mark demo seeded true after restore so an intentionally empty backup is never auto-re-seeded.
        prefs.edit()
            .putString(KEY_CURRENCY, restoredCurrency.code)
            .putBoolean(KEY_REMINDERS_ENABLED, parsed.preferences.remindersEnabled)
            .putInt(KEY_REMINDER_DAYS_BEFORE, restoredDays)
            .putBoolean(KEY_DEMO_SEEDED, true)
            .apply()

        _currency.value = restoredCurrency
        _reminderSettings.value = ReminderSettings(
            enabled = parsed.preferences.remindersEnabled,
            daysBeforeDue = restoredDays,
        )

        return RestoreSummary(
            mode = RestoreMode.REPLACE,
            addedLoans = addedLoans,
            addedPayments = addedPayments,
            matchedExistingLoans = 0,
            skippedDuplicatePayments = 0,
            skippedConflictingLoans = 0,
            skippedConflictingPayments = 0,
            totalRestoredLoans = addedLoans,
            totalRestoredPayments = addedPayments,
        )
    }

    private fun paymentsMatch(a: PaymentEntity, b: PaymentEntity): Boolean {
        return a.borrowerId == b.borrowerId &&
            abs(a.amount - b.amount) < 0.01 &&
            a.paymentDateMillis == b.paymentDateMillis &&
            a.note.trim() == b.note.trim()
    }

    private fun loadLastBackupInfo(): LastBackupInfo? {
        val iso = prefs.getString(KEY_LAST_BACKUP_AT, null)?.takeIf { it.isNotBlank() } ?: return null
        val loans = prefs.getInt(KEY_LAST_BACKUP_LOAN_COUNT, 0)
        val payments = prefs.getInt(KEY_LAST_BACKUP_PAYMENT_COUNT, 0)
        return LastBackupInfo(
            exportedAtIso = iso,
            loanCount = loans,
            paymentCount = payments,
        )
    }

    companion object {
        const val PREFS_NAME = "lendbook_prefs"
        const val KEY_CURRENCY = "currency_code"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDER_DAYS_BEFORE = "reminder_days_before"
        const val KEY_DEMO_SEEDED = "demo_data_seeded_v1"
        const val KEY_LAST_BACKUP_AT = "last_backup_at_iso"
        const val KEY_LAST_BACKUP_LOAN_COUNT = "last_backup_loan_count"
        const val KEY_LAST_BACKUP_PAYMENT_COUNT = "last_backup_payment_count"
    }
}
