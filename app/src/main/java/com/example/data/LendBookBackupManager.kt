package com.example.data

import android.content.Context
import android.net.Uri
import com.example.domain.LoanCalculator
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class BackupPreferencesSnapshot(
    val currencyCode: String,
    val remindersEnabled: Boolean,
    val reminderDaysBefore: Int,
    val demoDataSeeded: Boolean,
)

data class ParsedAndroidBackup(
    val format: String,
    val schemaVersion: Int,
    val platform: String,
    val exportedAt: String,
    val appVersion: String,
    val records: List<BorrowerWithPayments>,
    val preferences: BackupPreferencesSnapshot,
)

data class BackupPreview(
    val exportedAt: String,
    val appVersion: String,
    val platform: String,
    val schemaVersion: Int,
    val totalLoans: Int,
    val lentLoans: Int,
    val borrowedLoans: Int,
    val totalPayments: Int,
    val isEmptyBackup: Boolean,
    val currencyCode: String,
    val remindersEnabled: Boolean,
    val parsed: ParsedAndroidBackup,
)

data class LastBackupInfo(
    val exportedAtIso: String,
    val loanCount: Int,
    val paymentCount: Int,
)

data class RestoreSummary(
    val mode: RestoreMode,
    val addedLoans: Int,
    val addedPayments: Int,
    val matchedExistingLoans: Int,
    val skippedDuplicatePayments: Int,
    val skippedConflictingLoans: Int,
    val skippedConflictingPayments: Int,
    val totalRestoredLoans: Int,
    val totalRestoredPayments: Int,
)

enum class RestoreMode {
    MERGE,
    REPLACE,
}

sealed interface BackupParseResult {
    data class Success(val preview: BackupPreview) : BackupParseResult
    data class Error(val message: String) : BackupParseResult
}

object LendBookBackupManager {
    const val FORMAT_ID = "lendbook-backup"
    const val SCHEMA_VERSION = 1
    const val PLATFORM_ANDROID = "android"
    const val PLATFORM_PWA = "pwa"
    private const val MAX_BACKUP_BYTES = 15 * 1024 * 1024 // 15 MB safety limit

    fun suggestedBackupFileName(prefix: String = "LendBook-Backup", nowMillis: Long = System.currentTimeMillis()): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return "$prefix-${dateFmt.format(Date(nowMillis))}.json"
    }

    fun formatIsoUtc(millis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    fun serializeBackup(
        records: List<BorrowerWithPayments>,
        preferences: BackupPreferencesSnapshot,
        appVersion: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val borrowersJson = JSONArray()
        for (record in records.sortedBy { it.borrower.id }) {
            val b = record.borrower
            val paymentsJson = JSONArray()
            for (p in record.payments.sortedBy { it.id }) {
                paymentsJson.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("borrowerId", p.borrowerId)
                        put("amount", p.amount)
                        put("paymentDateMillis", p.paymentDateMillis)
                        put("note", p.note)
                        put("createdAtMillis", p.createdAtMillis)
                    }
                )
            }
            borrowersJson.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("phone", b.phone)
                    put("principalAmount", b.principalAmount)
                    put("annualInterestRate", b.annualInterestRate)
                    put("interestType", b.interestType)
                    put("interestMode", b.interestMode)
                    put("contactKey", b.contactKey)
                    put("direction", b.direction)
                    put("tenureMonths", b.tenureMonths)
                    put("startDateMillis", b.startDateMillis)
                    put("notes", b.notes)
                    put("createdAtMillis", b.createdAtMillis)
                    put("payments", paymentsJson)
                }
            )
        }

        val prefsJson = JSONObject().apply {
            put(LendBookRepository.KEY_CURRENCY, preferences.currencyCode)
            put(LendBookRepository.KEY_REMINDERS_ENABLED, preferences.remindersEnabled)
            put(LendBookRepository.KEY_REMINDER_DAYS_BEFORE, preferences.reminderDaysBefore)
            put(LendBookRepository.KEY_DEMO_SEEDED, preferences.demoDataSeeded)
        }

        val dataJson = JSONObject().apply {
            put("borrowers", borrowersJson)
            put("preferences", prefsJson)
        }

        return JSONObject().apply {
            put("format", FORMAT_ID)
            put("schemaVersion", SCHEMA_VERSION)
            put("platform", PLATFORM_ANDROID)
            put("exportedAt", formatIsoUtc(exportedAtMillis))
            put("appVersion", appVersion)
            put("data", dataJson)
        }.toString(2)
    }

    fun parseAndValidateBackup(jsonText: String): BackupParseResult {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) {
            return BackupParseResult.Error("The selected file is empty.")
        }

        val root = try {
            JSONObject(trimmed)
        } catch (_: JSONException) {
            return BackupParseResult.Error("The selected file is not a valid JSON backup.")
        }

        val format = readStrictString(root, "format")
        if (format != FORMAT_ID) {
            return BackupParseResult.Error("Unrecognized backup file. Please choose a valid LendBook JSON backup.")
        }

        val versionLong = readStrictLong(root, "schemaVersion")
            ?: return BackupParseResult.Error("Backup file is missing a valid schema version.")
        if (versionLong != SCHEMA_VERSION.toLong()) {
            return BackupParseResult.Error(
                "Unsupported backup version ($versionLong). Please update LendBook to restore this file."
            )
        }

        val platform = readStrictString(root, "platform")
            ?: return BackupParseResult.Error("Backup file is missing its platform identifier.")
        if (platform == PLATFORM_PWA) {
            return BackupParseResult.Error(
                "This backup was exported from the LendBook Web/PWA app. Android and PWA backups are separate and cannot be cross-imported."
            )
        }
        if (platform != PLATFORM_ANDROID) {
            return BackupParseResult.Error("Incompatible backup platform \"$platform\". Expected Android LendBook backup.")
        }

        val exportedAt = readStrictString(root, "exportedAt")
            ?: return BackupParseResult.Error("Backup file is missing its export timestamp.")
        val appVersion = readOptionalString(root, "appVersion", "1.0")
            ?: return BackupParseResult.Error("Backup file has an invalid app version field.")

        val dataObj = root.opt("data") as? JSONObject
            ?: return BackupParseResult.Error("Backup file is missing the data payload.")

        val borrowersArray = dataObj.opt("borrowers") as? JSONArray
            ?: return BackupParseResult.Error("Backup file is missing the borrowers list.")

        val seenBorrowerIds = HashSet<Long>()
        val seenPaymentIds = HashSet<Long>()
        val records = ArrayList<BorrowerWithPayments>(borrowersArray.length())

        for (i in 0 until borrowersArray.length()) {
            val bObj = borrowersArray.opt(i) as? JSONObject
                ?: return BackupParseResult.Error("Loan record #${i + 1} is corrupted.")

            val id = readStrictLong(bObj, "id")
            if (id == null || id <= 0L) {
                return BackupParseResult.Error("Loan record #${i + 1} is missing a valid numeric ID.")
            }
            if (!seenBorrowerIds.add(id)) {
                return BackupParseResult.Error("Backup contains duplicate loan ID ($id) and cannot be safely restored.")
            }

            val name = readStrictString(bObj, "name")?.trim()
            if (name.isNullOrEmpty()) {
                return BackupParseResult.Error("Loan #$id is missing a contact name.")
            }
            val phone = readOptionalString(bObj, "phone", "")
                ?: return BackupParseResult.Error("Loan #$id has an invalid phone field.")
            val principal = readStrictDouble(bObj, "principalAmount")
            if (principal == null || principal < 0.0) {
                return BackupParseResult.Error("Loan #$id ($name) has an invalid principal amount.")
            }
            val rate = readStrictDouble(bObj, "annualInterestRate")
            if (rate == null || rate < 0.0) {
                return BackupParseResult.Error("Loan #$id ($name) has an invalid interest rate.")
            }

            val interestType = readOptionalString(bObj, "interestType", "SIMPLE")
                ?.takeIf { it in setOf("SIMPLE", "COMPOUND") }
                ?: return BackupParseResult.Error("Loan #$id ($name) has an unsupported interest type.")
            val interestMode = readOptionalString(bObj, "interestMode", "FIXED")
                ?.takeIf { it in setOf("FIXED", "REDUCING") }
                ?: return BackupParseResult.Error("Loan #$id ($name) has an unsupported interest mode.")
            val direction = readOptionalString(bObj, "direction", "LENT")
                ?.takeIf { it in setOf("LENT", "BORROWED") }
                ?: return BackupParseResult.Error("Loan #$id ($name) has an unsupported loan direction.")

            val tenureLong = readStrictLong(bObj, "tenureMonths")
            if (tenureLong == null || tenureLong < 1L || tenureLong > Int.MAX_VALUE) {
                return BackupParseResult.Error("Loan #$id ($name) has an invalid tenure.")
            }
            val startDateMillis = readStrictLong(bObj, "startDateMillis")
            if (startDateMillis == null || startDateMillis <= 0L) {
                return BackupParseResult.Error("Loan #$id ($name) is missing a valid start date.")
            }
            val createdAtMillis = if (bObj.has("createdAtMillis") && !bObj.isNull("createdAtMillis")) {
                readStrictLong(bObj, "createdAtMillis")?.takeIf { it >= 0L }
                    ?: return BackupParseResult.Error("Loan #$id ($name) has an invalid created timestamp.")
            } else {
                startDateMillis
            }
            val notes = readOptionalString(bObj, "notes", "")
                ?: return BackupParseResult.Error("Loan #$id ($name) has an invalid notes field.")
            val rawContactKey = readOptionalString(bObj, "contactKey", "")
                ?: return BackupParseResult.Error("Loan #$id ($name) has an invalid contact key.")
            val contactKey = rawContactKey.trim().ifEmpty {
                LoanCalculator.computeContactKey(name, phone.trim())
            }

            val paymentsArray = bObj.opt("payments") as? JSONArray
                ?: return BackupParseResult.Error("Loan #$id ($name) is missing its payments array.")

            val payments = ArrayList<PaymentEntity>(paymentsArray.length())
            for (pIdx in 0 until paymentsArray.length()) {
                val pObj = paymentsArray.opt(pIdx) as? JSONObject
                    ?: return BackupParseResult.Error("Payment #${pIdx + 1} on loan \"$name\" is corrupted.")

                val pId = readStrictLong(pObj, "id")
                if (pId == null || pId <= 0L) {
                    return BackupParseResult.Error("Payment #${pIdx + 1} on loan \"$name\" has an invalid ID.")
                }
                if (!seenPaymentIds.add(pId)) {
                    return BackupParseResult.Error("Backup contains duplicate payment ID ($pId) and cannot be safely restored.")
                }

                val pBorrowerId = if (pObj.has("borrowerId") && !pObj.isNull("borrowerId")) {
                    readStrictLong(pObj, "borrowerId")
                } else {
                    id
                }
                if (pBorrowerId == null || pBorrowerId != id) {
                    return BackupParseResult.Error("Payment #$pId does not match parent loan \"$name\".")
                }

                val pAmount = readStrictDouble(pObj, "amount")
                if (pAmount == null || pAmount <= 0.0) {
                    return BackupParseResult.Error("Payment #$pId on loan \"$name\" has an invalid amount.")
                }
                val pDateMillis = readStrictLong(pObj, "paymentDateMillis")
                if (pDateMillis == null || pDateMillis <= 0L) {
                    return BackupParseResult.Error("Payment #$pId on loan \"$name\" is missing a valid date.")
                }
                val pNote = readOptionalString(pObj, "note", "")
                    ?: return BackupParseResult.Error("Payment #$pId on loan \"$name\" has an invalid note.")
                val pCreatedAt = if (pObj.has("createdAtMillis") && !pObj.isNull("createdAtMillis")) {
                    readStrictLong(pObj, "createdAtMillis")?.takeIf { it >= 0L }
                        ?: return BackupParseResult.Error("Payment #$pId on loan \"$name\" has an invalid timestamp.")
                } else {
                    pDateMillis
                }

                payments.add(
                    PaymentEntity(
                        id = pId,
                        borrowerId = id,
                        amount = pAmount,
                        paymentDateMillis = pDateMillis,
                        note = pNote.trim(),
                        createdAtMillis = pCreatedAt,
                    )
                )
            }

            records.add(
                BorrowerWithPayments(
                    borrower = BorrowerEntity(
                        id = id,
                        name = name,
                        phone = phone.trim(),
                        principalAmount = principal,
                        annualInterestRate = rate,
                        interestType = interestType,
                        interestMode = interestMode,
                        contactKey = contactKey,
                        direction = direction,
                        tenureMonths = tenureLong.toInt(),
                        startDateMillis = startDateMillis,
                        notes = notes.trim(),
                        createdAtMillis = createdAtMillis,
                    ),
                    payments = payments,
                )
            )
        }

        val prefsObj = if (dataObj.has("preferences") && !dataObj.isNull("preferences")) {
            dataObj.opt("preferences") as? JSONObject
                ?: return BackupParseResult.Error("Backup preferences block is corrupted.")
        } else {
            JSONObject()
        }

        val currencyCode = readOptionalString(prefsObj, LendBookRepository.KEY_CURRENCY, "INR")
            ?.let { SupportedCurrencies.fromCode(it).code }
            ?: return BackupParseResult.Error("Backup currency preference is invalid.")
        val remindersEnabled = if (prefsObj.has(LendBookRepository.KEY_REMINDERS_ENABLED) && !prefsObj.isNull(LendBookRepository.KEY_REMINDERS_ENABLED)) {
            readStrictBoolean(prefsObj, LendBookRepository.KEY_REMINDERS_ENABLED)
                ?: return BackupParseResult.Error("Backup reminders preference is invalid.")
        } else {
            false
        }
        val reminderDays = if (prefsObj.has(LendBookRepository.KEY_REMINDER_DAYS_BEFORE) && !prefsObj.isNull(LendBookRepository.KEY_REMINDER_DAYS_BEFORE)) {
            val d = readStrictLong(prefsObj, LendBookRepository.KEY_REMINDER_DAYS_BEFORE)
                ?: return BackupParseResult.Error("Backup reminder days preference is invalid.")
            d.toInt().coerceIn(1, 90)
        } else {
            7
        }
        val demoSeeded = if (prefsObj.has(LendBookRepository.KEY_DEMO_SEEDED) && !prefsObj.isNull(LendBookRepository.KEY_DEMO_SEEDED)) {
            readStrictBoolean(prefsObj, LendBookRepository.KEY_DEMO_SEEDED)
                ?: return BackupParseResult.Error("Backup demo-seeded preference is invalid.")
        } else {
            true
        }

        val parsed = ParsedAndroidBackup(
            format = format,
            schemaVersion = SCHEMA_VERSION,
            platform = platform,
            exportedAt = exportedAt,
            appVersion = appVersion,
            records = records,
            preferences = BackupPreferencesSnapshot(
                currencyCode = currencyCode,
                remindersEnabled = remindersEnabled,
                reminderDaysBefore = reminderDays,
                demoDataSeeded = demoSeeded,
            ),
        )

        val lentCount = records.count { it.borrower.direction == "LENT" }
        val borrowedCount = records.count { it.borrower.direction == "BORROWED" }
        val totalPayments = records.sumOf { it.payments.size }

        return BackupParseResult.Success(
            BackupPreview(
                exportedAt = exportedAt,
                appVersion = appVersion,
                platform = platform,
                schemaVersion = SCHEMA_VERSION,
                totalLoans = records.size,
                lentLoans = lentCount,
                borrowedLoans = borrowedCount,
                totalPayments = totalPayments,
                isEmptyBackup = records.isEmpty(),
                currencyCode = currencyCode,
                remindersEnabled = remindersEnabled,
                parsed = parsed,
            )
        )
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> {
        return runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Could not open destination file for writing.")
            stream.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        }
    }

    fun readTextFromUri(context: Context, uri: Uri): Result<String> {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Could not open selected backup file.")
            stream.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var totalRead = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalRead += read
                    if (totalRead > MAX_BACKUP_BYTES) {
                        error("Selected file is too large to be a valid LendBook backup.")
                    }
                    out.write(buffer, 0, read)
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }
        }
    }

    private fun readStrictString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.opt(key) as? String
    }

    private fun readOptionalString(obj: JSONObject, key: String, default: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return default
        return obj.opt(key) as? String
    }

    private fun readStrictLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return when (val raw = obj.opt(key)) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> null
        }
    }

    private fun readStrictDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key) as? Number ?: return null
        val value = raw.toDouble()
        return if (value.isNaN() || value.isInfinite()) null else value
    }

    private fun readStrictBoolean(obj: JSONObject, key: String): Boolean? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.opt(key) as? Boolean
    }
}
