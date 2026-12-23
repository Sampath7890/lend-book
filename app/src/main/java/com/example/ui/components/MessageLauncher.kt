package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.CurrencyOption
import com.example.domain.BorrowerLoanSummary
import com.example.domain.ContactGroupSummary
import com.example.domain.LoanCalculator

object MessageLauncher {
    fun sendCustomLoanMessage(
        context: Context,
        borrower: BorrowerLoanSummary,
        currency: CurrencyOption,
    ) {
        val messageBody = LoanCalculator.buildReminderMessage(borrower, currency)
        dispatchMessage(context, borrower.name, borrower.phone, messageBody)
    }

    fun sendCustomContactMessage(
        context: Context,
        contact: ContactGroupSummary,
        currency: CurrencyOption,
    ) {
        val messageBody = LoanCalculator.buildContactReminderMessage(contact, currency)
        dispatchMessage(context, contact.name, contact.phone, messageBody)
    }

    private fun dispatchMessage(
        context: Context,
        recipientName: String,
        phone: String,
        messageBody: String,
    ) {
        val smsUri = if (phone.isNotBlank()) {
            Uri.parse("smsto:${Uri.encode(phone.trim())}")
        } else {
            Uri.parse("smsto:")
        }
        val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", messageBody)
        }

        try {
            context.startActivity(smsIntent)
        } catch (_: ActivityNotFoundException) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, messageBody)
            }
            try {
                context.startActivity(Intent.createChooser(shareIntent, "Send loan update to $recipientName"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No messaging app found", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
