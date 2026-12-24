package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupParseResult
import com.example.data.BorrowerEntity
import com.example.data.LendBookBackupManager
import com.example.data.LendBookDatabase
import com.example.data.LendBookRepository
import com.example.data.PaymentEntity
import com.example.data.RestoreMode
import com.example.data.SupportedCurrencies
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreTest {

    private lateinit var context: Context
    private lateinit var db: LendBookDatabase
    private lateinit var repository: LendBookRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        db = Room.inMemoryDatabaseBuilder(context, LendBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LendBookRepository(db.lendBookDao(), context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedCustomLoans() {
        val dao = db.lendBookDao()
        dao.insertBorrowerAbort(
            BorrowerEntity(
                id = 101L,
                name = "Ramesh Kumar",
                phone = "9876543210",
                principalAmount = 100_000.0,
                annualInterestRate = 18.0,
                interestType = "SIMPLE",
                interestMode = "FIXED",
                contactKey = "ramesh kumar|9876543210",
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = 1_700_000_000_000L,
                notes = "Shop loan",
                createdAtMillis = 1_700_000_000_123L,
            )
        )
        dao.insertPaymentAbort(
            PaymentEntity(
                id = 501L,
                borrowerId = 101L,
                amount = 25_000.0,
                paymentDateMillis = 1_705_000_000_000L,
                note = "UPI transfer",
                createdAtMillis = 1_705_000_000_456L,
            )
        )
        dao.insertBorrowerAbort(
            BorrowerEntity(
                id = 102L,
                name = "Suresh Rao",
                phone = "9811122334",
                principalAmount = 75_000.0,
                annualInterestRate = 12.0,
                interestType = "COMPOUND",
                interestMode = "REDUCING",
                contactKey = "suresh rao|9811122334",
                direction = "BORROWED",
                tenureMonths = 24,
                startDateMillis = 1_701_000_000_000L,
                notes = "Working capital",
                createdAtMillis = 1_701_000_000_789L,
            )
        )
        dao.insertPaymentAbort(
            PaymentEntity(
                id = 502L,
                borrowerId = 102L,
                amount = 15_000.0,
                paymentDateMillis = 1_706_000_000_000L,
                note = "Bank NEFT",
                createdAtMillis = 1_706_000_000_999L,
            )
        )
        repository.setCurrency(SupportedCurrencies.fromCode("USD"))
        repository.setRemindersEnabled(true)
        repository.setReminderDaysBefore(14)
    }

    @Test
    fun exportAndRestoreIntoEmptyDatabasePreservesAllFieldsAndPreferences() = runTest {
        seedCustomLoans()
        val (jsonText, info) = repository.buildBackupJson("1.0")
        assertEquals(2, info.loanCount)
        assertEquals(2, info.paymentCount)

        // Fresh empty DB + repository
        val freshDb = Room.inMemoryDatabaseBuilder(context, LendBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            val freshRepo = LendBookRepository(freshDb.lendBookDao(), context, freshDb)

            val parseRes = LendBookBackupManager.parseAndValidateBackup(jsonText)
            assertTrue("Expected valid backup parse", parseRes is BackupParseResult.Success)
            val preview = (parseRes as BackupParseResult.Success).preview

            assertEquals(2, preview.totalLoans)
            assertEquals(1, preview.lentLoans)
            assertEquals(1, preview.borrowedLoans)
            assertEquals(2, preview.totalPayments)
            assertEquals("USD", preview.currencyCode)
            assertTrue(preview.remindersEnabled)

            val summary = freshRepo.replaceWithBackup(preview.parsed)
            assertEquals(RestoreMode.REPLACE, summary.mode)
            assertEquals(2, summary.totalRestoredLoans)
            assertEquals(2, summary.totalRestoredPayments)

            val restored = freshRepo.getAllBorrowersSnapshot().sortedBy { it.borrower.id }
            assertEquals(2, restored.size)
            assertEquals("Ramesh Kumar", restored[0].borrower.name)
            assertEquals("LENT", restored[0].borrower.direction)
            assertEquals(101L, restored[0].borrower.id)
            assertEquals(25_000.0, restored[0].payments.single().amount, 0.01)
            assertEquals("UPI transfer", restored[0].payments.single().note)

            assertEquals("Suresh Rao", restored[1].borrower.name)
            assertEquals("BORROWED", restored[1].borrower.direction)
            assertEquals("COMPOUND", restored[1].borrower.interestType)
            assertEquals("REDUCING", restored[1].borrower.interestMode)
            assertEquals(15_000.0, restored[1].payments.single().amount, 0.01)

            assertEquals("USD", freshRepo.currency.value.code)
            assertTrue(freshRepo.reminderSettings.value.enabled)
            assertEquals(14, freshRepo.reminderSettings.value.daysBeforeDue)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun mergeIntoPopulatedDatabaseIsIdempotentAndPreservesExistingRecords() = runTest {
        seedCustomLoans()
        val (fullBackupJson, _) = repository.buildBackupJson("1.0")
        val fullPreview = (LendBookBackupManager.parseAndValidateBackup(fullBackupJson) as BackupParseResult.Success).preview

        // Simulate device already having loan 101 (with an updated phone/notes) & payment 501,
        // plus a separate loan 201 that shouldn't be deleted.
        db.lendBookDao().deleteAllPayments()
        db.lendBookDao().deleteAllBorrowers()
        db.lendBookDao().insertBorrowerAbort(
            BorrowerEntity(
                id = 101L,
                name = "Ramesh Kumar",
                phone = "9999999999",
                principalAmount = 100_000.0,
                annualInterestRate = 18.0,
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = 1_700_000_000_000L,
                notes = "Keep local note intact",
            )
        )
        db.lendBookDao().insertPaymentAbort(
            PaymentEntity(
                id = 501L,
                borrowerId = 101L,
                amount = 25_000.0,
                paymentDateMillis = 1_705_000_000_000L,
                note = "UPI transfer",
            )
        )
        db.lendBookDao().insertBorrowerAbort(
            BorrowerEntity(
                id = 201L,
                name = "Local Only Lender",
                principalAmount = 30_000.0,
                annualInterestRate = 10.0,
                direction = "BORROWED",
                tenureMonths = 6,
                startDateMillis = 1_702_000_000_000L,
            )
        )

        val firstMerge = repository.mergeBackup(fullPreview.parsed)
        assertEquals(1, firstMerge.addedLoans) // Loan 102 added; 101 already present
        assertEquals(1, firstMerge.addedPayments) // Payment 502 added; 501 duplicate skipped
        assertEquals(1, firstMerge.matchedExistingLoans)
        assertEquals(1, firstMerge.skippedDuplicatePayments)
        assertEquals(3, firstMerge.totalRestoredLoans)

        val afterFirst = db.lendBookDao().getAllBorrowersWithPaymentsOnce().associateBy { it.borrower.id }
        assertEquals("9999999999", afterFirst.getValue(101L).borrower.phone)
        assertEquals("Keep local note intact", afterFirst.getValue(101L).borrower.notes)
        assertNotNull(afterFirst[102L])
        assertNotNull(afterFirst[201L])

        // Double restore: merging the exact same backup again must add zero records
        val secondMerge = repository.mergeBackup(fullPreview.parsed)
        assertEquals(0, secondMerge.addedLoans)
        assertEquals(0, secondMerge.addedPayments)
        assertEquals(2, secondMerge.skippedDuplicatePayments)
        assertEquals(3, secondMerge.totalRestoredLoans)
    }

    @Test
    fun mergeSkipsConflictingBorrowerIdsWithoutCorruptingExistingLoan() = runTest {
        db.lendBookDao().insertBorrowerAbort(
            BorrowerEntity(
                id = 1L,
                name = "Existing Person",
                principalAmount = 50_000.0,
                annualInterestRate = 12.0,
                direction = "LENT",
                tenureMonths = 12,
                startDateMillis = 1_700_000_000_000L,
            )
        )

        val conflictingBackup = JSONObject().apply {
            put("format", LendBookBackupManager.FORMAT_ID)
            put("schemaVersion", 1)
            put("platform", "android")
            put("exportedAt", "2026-12-24T10:00:00Z")
            put("appVersion", "1.0")
            put(
                "data",
                JSONObject().apply {
                    put(
                        "borrowers",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("id", 1L)
                                    put("name", "Different Contact")
                                    put("principalAmount", 80_000.0)
                                    put("annualInterestRate", 14.0)
                                    put("interestType", "SIMPLE")
                                    put("interestMode", "FIXED")
                                    put("direction", "LENT")
                                    put("tenureMonths", 12)
                                    put("startDateMillis", 1_700_000_000_000L)
                                    put(
                                        "payments",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("id", 77L)
                                                    put("borrowerId", 1L)
                                                    put("amount", 5_000.0)
                                                    put("paymentDateMillis", 1_701_000_000_000L)
                                                    put("note", "Should not attach to Existing Person")
                                                }
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    )
                    put("preferences", JSONObject())
                }
            )
        }.toString()

        val preview = (LendBookBackupManager.parseAndValidateBackup(conflictingBackup) as BackupParseResult.Success).preview
        val merge = repository.mergeBackup(preview.parsed)

        assertEquals(0, merge.addedLoans)
        assertEquals(0, merge.addedPayments)
        assertEquals(1, merge.skippedConflictingLoans)
        assertEquals(1, merge.skippedConflictingPayments)

        val current = db.lendBookDao().getAllBorrowersWithPaymentsOnce().single()
        assertEquals("Existing Person", current.borrower.name)
        assertTrue(current.payments.isEmpty())
    }

    @Test
    fun corruptedWrongPlatformUnsupportedVersionAndIncompleteRecordsAreRejected() {
        assertTrue(LendBookBackupManager.parseAndValidateBackup("") is BackupParseResult.Error)
        assertTrue(LendBookBackupManager.parseAndValidateBackup("{not json") is BackupParseResult.Error)
        assertTrue(LendBookBackupManager.parseAndValidateBackup("[]") is BackupParseResult.Error)

        val pwaBackup = JSONObject().apply {
            put("format", "lendbook-backup")
            put("schemaVersion", 1)
            put("platform", "pwa")
            put("exportedAt", "2026-12-24T10:00:00Z")
            put("data", JSONObject().apply { put("borrowers", JSONArray()) })
        }.toString()
        val pwaErr = LendBookBackupManager.parseAndValidateBackup(pwaBackup)
        assertTrue(pwaErr is BackupParseResult.Error)
        assertTrue((pwaErr as BackupParseResult.Error).message.contains("PWA"))

        val unsupportedVer = JSONObject().apply {
            put("format", "lendbook-backup")
            put("schemaVersion", 99)
            put("platform", "android")
            put("exportedAt", "2026-12-24T10:00:00Z")
            put("data", JSONObject().apply { put("borrowers", JSONArray()) })
        }.toString()
        val verErr = LendBookBackupManager.parseAndValidateBackup(unsupportedVer)
        assertTrue(verErr is BackupParseResult.Error)
        assertTrue((verErr as BackupParseResult.Error).message.contains("Unsupported"))

        val missingNameLoan = JSONObject().apply {
            put("format", "lendbook-backup")
            put("schemaVersion", 1)
            put("platform", "android")
            put("exportedAt", "2026-12-24T10:00:00Z")
            put(
                "data",
                JSONObject().apply {
                    put(
                        "borrowers",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("id", 5L)
                                    put("name", "")
                                    put("principalAmount", 1000.0)
                                    put("annualInterestRate", 12.0)
                                    put("tenureMonths", 12)
                                    put("startDateMillis", 1_700_000_000_000L)
                                    put("payments", JSONArray())
                                }
                            )
                        }
                    )
                }
            )
        }.toString()
        assertTrue(LendBookBackupManager.parseAndValidateBackup(missingNameLoan) is BackupParseResult.Error)
    }

    @Test
    fun emptyBackupReplacePreventsDemoReseeding() = runTest {
        seedCustomLoans()
        assertEquals(2, repository.getAllBorrowersSnapshot().size)

        val emptyJson = LendBookBackupManager.serializeBackup(
            records = emptyList(),
            preferences = com.example.data.BackupPreferencesSnapshot(
                currencyCode = "EUR",
                remindersEnabled = false,
                reminderDaysBefore = 7,
                demoDataSeeded = false,
            ),
            appVersion = "1.0",
        )

        val parseRes = LendBookBackupManager.parseAndValidateBackup(emptyJson)
        assertTrue(parseRes is BackupParseResult.Success)
        val preview = (parseRes as BackupParseResult.Success).preview
        assertTrue(preview.isEmptyBackup)

        val summary = repository.replaceWithBackup(preview.parsed)
        assertEquals(0, summary.totalRestoredLoans)
        assertTrue(repository.getAllBorrowersSnapshot().isEmpty())
        assertEquals("EUR", repository.currency.value.code)

        // Calling seedDemoDataIfEmpty afterward must NOT overwrite intentionally empty restored ledger!
        repository.seedDemoDataIfEmpty()
        assertTrue(repository.getAllBorrowersSnapshot().isEmpty())

        val prefs = context.getSharedPreferences(LendBookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        assertFalse(!prefs.getBoolean(LendBookRepository.KEY_DEMO_SEEDED, false))
    }
}
