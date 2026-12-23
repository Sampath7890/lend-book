package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LendBookRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DueReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(LendBookRepository.KEY_REMINDERS_ENABLED, false)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                DueReminderScheduler.evaluateAndPostNotification(
                    context = context.applicationContext,
                    showIfAllClear = false,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
