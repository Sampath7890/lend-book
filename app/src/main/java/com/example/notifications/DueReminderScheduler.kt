package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LendBookDatabase
import com.example.data.LendBookRepository
import com.example.data.SupportedCurrencies
import com.example.domain.LoanCalculator
import com.example.domain.LoanStatus
import java.util.Calendar

object DueReminderScheduler {
    const val CHANNEL_ID = "lendbook_due_reminders"
    const val EXTRA_CONTACT_KEY = "extra_contact_key"
    const val EXTRA_LOAN_ID = "extra_loan_id"
    private const val NOTIFICATION_ID = 2001
    private const val REQUEST_CODE = 4401

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Due-Date Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Daily alerts for loans that are due soon or overdue."
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun scheduleDailyReminder(context: Context) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildAlarmPendingIntent(context)

        val triggerCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerCal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent,
        )
    }

    fun cancelDailyReminder(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(buildAlarmPendingIntent(context))
    }

    fun scheduleIfEnabled(context: Context) {
        ensureChannel(context)
        val prefs = context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(LendBookRepository.KEY_REMINDERS_ENABLED, false)) {
            scheduleDailyReminder(context)
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DueReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    suspend fun evaluateAndPostNotification(
        context: Context,
        showIfAllClear: Boolean = false,
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val prefs = context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        val daysBeforeDue = prefs.getInt(LendBookRepository.KEY_REMINDER_DAYS_BEFORE, 7)
        val currencyCode = prefs.getString(LendBookRepository.KEY_CURRENCY, "INR") ?: "INR"
        val currency = SupportedCurrencies.fromCode(currencyCode)

        val dao = LendBookDatabase.getInstance(context).lendBookDao()
        val records = dao.getAllBorrowersWithPaymentsOnce()
        val today = System.currentTimeMillis()
        val summaries = records.map { LoanCalculator.summarizeBorrower(it, today) }

        val alertLoans = summaries.filter {
            it.status != LoanStatus.SETTLED && it.daysLeft <= daysBeforeDue
        }.sortedBy { it.daysLeft }

        if (alertLoans.isEmpty() && !showIfAllClear) return false

        val mostUrgentLoan = alertLoans.firstOrNull()
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (mostUrgentLoan != null) {
                putExtra(EXTRA_CONTACT_KEY, mostUrgentLoan.contactKey)
                putExtra(EXTRA_LOAN_ID, mostUrgentLoan.id)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title: String
        val body: String
        val bigText: String
        var hasOverdue = false

        if (alertLoans.isEmpty()) {
            title = "All loans are on track"
            body = "No loans are overdue or due within the next $daysBeforeDue days."
            bigText = body
        } else {
            val overdueCount = alertLoans.count { it.daysLeft < 0 }
            hasOverdue = overdueCount > 0
            val dueTotal = alertLoans.sumOf { it.remainingBalance }
            title = if (overdueCount > 0) {
                "$overdueCount Overdue • ${alertLoans.size} Loan Alert${if (alertLoans.size == 1) "" else "s"}"
            } else {
                "${alertLoans.size} Loan${if (alertLoans.size == 1) "" else "s"} Due Soon"
            }
            val first = alertLoans.first()
            body = "${first.name} (${LoanCalculator.formatDaysLeftShort(first)}) • ${LoanCalculator.formatMoney(dueTotal, currency)} due"

            bigText = buildString {
                alertLoans.take(5).forEachIndexed { idx, loan ->
                    if (idx > 0) append("\n")
                    append("• ${loan.name}: ${LoanCalculator.formatMoney(loan.remainingBalance, currency)} (${LoanCalculator.formatDaysLeftShort(loan)})")
                }
                if (alertLoans.size > 5) {
                    append("\n+ ${alertLoans.size - 5} more")
                }
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (hasOverdue) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
