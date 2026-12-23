package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LendBookRepository

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(LendBookRepository.KEY_REMINDERS_ENABLED, false)) {
            DueReminderScheduler.scheduleDailyReminder(context.applicationContext)
        }
    }
}
