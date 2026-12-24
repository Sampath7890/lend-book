package com.example

import com.example.data.BorrowerEntity
import com.example.data.BorrowerWithPayments
import com.example.data.PaymentEntity
import com.example.data.SupportedCurrencies
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.domain.LoanStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class LoanCalculatorTest {

    private fun dateMillis(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun oneYearSimpleInterestAndCountdownAreAccurate() {
        val start = dateMillis(2026, Calendar.JANUARY, 1)
        val today = dateMillis(2026, Calendar.JULY, 1)

        val record = BorrowerWithPayments(
            borrower = BorrowerEntity(
                id = 1L,
                name = "Ramesh Kumar",
                principalAmount = 50_000.0,
                annualInterestRate = 12.0,
                tenureMonths = 12,
                startDateMillis = start,
            ),
            payments = listOf(
                PaymentEntity(id = 1L, borrowerId = 1L, amount = 10_000.0, paymentDateMillis = today, note = "Cash")
            ),
        )

        val summary = LoanCalculator.summarizeBorrower(record, todayMillis = today)
        assertEquals(6_000.0, summary.totalInterest, 0.01)
        assertEquals(56_000.0, summary.totalPayable, 0.01)
        assertEquals(10_000.0, summary.totalPaid, 0.01)
        assertEquals(46_000.0, summary.remainingBalance, 0.01)
        assertEquals(40_000.0, summary.outstandingPrincipal, 0.01)
        assertEquals(184, summary.daysLeft)
        assertEquals(LoanStatus.ACTIVE, summary.status)
    }

    @Test
    fun overdueAndSettledStatusesCalculateProperly() {
        val start = dateMillis(2025, Calendar.JANUARY, 1)
        val today = dateMillis(2026, Calendar.JANUARY, 11) // 10 days past 1-year due date

        val overdueRecord = BorrowerWithPayments(
            borrower = BorrowerEntity(
                id = 2L,
                name = "Suresh",
                principalAmount = 20_000.0,
                annualInterestRate = 10.0,
                tenureMonths = 12,
                startDateMillis = start,
            ),
            payments = emptyList(),
        )
        val overdueSummary = LoanCalculator.summarizeBorrower(overdueRecord, todayMillis = today)
        assertEquals(-10, overdueSummary.daysLeft)
        assertEquals(LoanStatus.OVERDUE, overdueSummary.status)

        val settledRecord = overdueRecord.copy(
            payments = listOf(
                PaymentEntity(id = 2L, borrowerId = 2L, amount = 22_000.0, paymentDateMillis = today, note = "Full")
            )
        )
        val settledSummary = LoanCalculator.summarizeBorrower(settledRecord, todayMillis = today)
        assertEquals(0.0, settledSummary.remainingBalance, 0.01)
        assertEquals(0.0, settledSummary.outstandingPrincipal, 0.01)
        assertEquals(LoanStatus.SETTLED, settledSummary.status)

        val portfolio = LoanCalculator.summarizePortfolio(listOf(overdueSummary, settledSummary))
        assertEquals(20_000.0, portfolio.totalCurrentlyLentOut, 0.01)
        assertEquals(22_000.0, portfolio.totalRemainingWithInterest, 0.01)
        assertEquals(22_000.0, portfolio.totalCollected, 0.01)
        assertEquals(1, portfolio.activeBorrowersCount)
        assertEquals(1, portfolio.overdueCount)
        assertEquals(1, portfolio.settledCount)
    }

    @Test
    fun currencyFormattingUsesIndianGroupingForInr() {
        val inr = SupportedCurrencies.fromCode("INR")
        assertEquals("₹1,50,000", LoanCalculator.formatMoney(150_000.0, inr))
        val usd = SupportedCurrencies.fromCode("USD")
        assertEquals("$150,000", LoanCalculator.formatMoney(150_000.0, usd))
    }

    @Test
    fun compoundInterestAndCustomMessageWorkCorrectly() {
        val start = dateMillis(2026, Calendar.JANUARY, 1)
        val today = dateMillis(2026, Calendar.JULY, 1)
        val inr = SupportedCurrencies.fromCode("INR")

        val compoundInterest = LoanCalculator.computeCompoundInterest(
            principal = 10_000.0,
            annualInterestRatePercent = 10.0,
            tenureMonths = 24,
        )
        assertEquals(2_100.0, compoundInterest, 0.01)

        val record = BorrowerWithPayments(
            borrower = BorrowerEntity(
                id = 3L,
                name = "Anil Verma",
                principalAmount = 10_000.0,
                annualInterestRate = 10.0,
                interestType = "COMPOUND",
                tenureMonths = 24,
                startDateMillis = start,
            ),
            payments = listOf(
                PaymentEntity(id = 3L, borrowerId = 3L, amount = 2_000.0, paymentDateMillis = today, note = "UPI")
            ),
        )

        val summary = LoanCalculator.summarizeBorrower(record, todayMillis = today)
        assertEquals(2_100.0, summary.totalInterest, 0.01)
        assertEquals(12_100.0, summary.totalPayable, 0.01)
        assertEquals(10_100.0, summary.remainingBalance, 0.01)

        val portfolio = LoanCalculator.summarizePortfolio(listOf(summary))
        assertEquals(10_000.0, portfolio.totalLentOutPrincipal, 0.01)
        assertEquals(2_100.0, portfolio.totalInterestAmount, 0.01)
        assertEquals(12_100.0, portfolio.totalAmountWithInterest, 0.01)
        assertEquals(2_000.0, portfolio.totalCollected, 0.01)

        val msg = LoanCalculator.buildReminderMessage(summary, inr)
        org.junit.Assert.assertTrue(msg.contains("Anil Verma"))
        org.junit.Assert.assertTrue(msg.contains("₹2,000"))
        org.junit.Assert.assertTrue(msg.contains("₹10,100"))
        org.junit.Assert.assertTrue(msg.contains("days left"))
    }

    @Test
    fun reducingBalanceMatchesFixedWithoutEarlyPaymentsAndSavesWithEarlyPayment() {
        val start = dateMillis(2026, Calendar.JANUARY, 1)
        val halfway = dateMillis(2026, Calendar.JULY, 2) // ~182 days of 365

        val baseEntity = BorrowerEntity(
            id = 10L,
            name = "Vikram",
            principalAmount = 50_000.0,
            annualInterestRate = 12.0,
            interestType = "SIMPLE",
            interestMode = "REDUCING",
            tenureMonths = 12,
            startDateMillis = start,
        )

        val noPaymentSummary = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(borrower = baseEntity, payments = emptyList()),
            todayMillis = halfway,
        )
        assertEquals(6_000.0, noPaymentSummary.fixedBaselineInterest, 0.01)
        assertEquals(6_000.0, noPaymentSummary.totalInterest, 0.01)
        assertEquals(0.0, noPaymentSummary.interestSaved, 0.01)

        val earlyPaySummary = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(
                borrower = baseEntity,
                payments = listOf(
                    PaymentEntity(
                        id = 100L,
                        borrowerId = 10L,
                        amount = 25_000.0,
                        paymentDateMillis = halfway,
                        note = "Half paid early",
                    )
                ),
            ),
            todayMillis = halfway,
        )
        // First ~182/365 yr on 50k @ 12% + last ~183/365 yr on 25k @ 12% ≈ 4,495.89
        org.junit.Assert.assertTrue(earlyPaySummary.totalInterest < earlyPaySummary.fixedBaselineInterest)
        assertEquals(4_495.89, earlyPaySummary.totalInterest, 10.0)
        assertEquals(
            earlyPaySummary.fixedBaselineInterest - earlyPaySummary.totalInterest,
            earlyPaySummary.interestSaved,
            0.01,
        )
        assertEquals(1_504.11, earlyPaySummary.interestSaved, 10.0)
    }

    @Test
    fun groupByContactMergesMultipleLoansAndBuildsCombinedMessage() {
        val start1 = dateMillis(2025, Calendar.JANUARY, 1) // overdue
        val start2 = dateMillis(2026, Calendar.JANUARY, 1) // active
        val today = dateMillis(2026, Calendar.MARCH, 1)
        val key = LoanCalculator.computeContactKey("Ramesh Kumar", "9876543210")
        val inr = SupportedCurrencies.fromCode("INR")

        val loan1 = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(
                borrower = BorrowerEntity(
                    id = 21L,
                    name = "Ramesh Kumar",
                    phone = "9876543210",
                    contactKey = key,
                    principalAmount = 50_000.0,
                    annualInterestRate = 12.0,
                    tenureMonths = 12,
                    startDateMillis = start1,
                ),
                payments = listOf(
                    PaymentEntity(id = 1L, borrowerId = 21L, amount = 10_000.0, paymentDateMillis = start2, note = "Cash")
                ),
            ),
            todayMillis = today,
        )
        val loan2 = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(
                borrower = BorrowerEntity(
                    id = 22L,
                    name = "Ramesh Kumar",
                    phone = "9876543210",
                    contactKey = key,
                    principalAmount = 20_000.0,
                    annualInterestRate = 10.0,
                    tenureMonths = 12,
                    startDateMillis = start2,
                ),
                payments = emptyList(),
            ),
            todayMillis = today,
        )

        val groups = LoanCalculator.groupByContact(listOf(loan1, loan2))
        assertEquals(1, groups.size)
        val contact = groups.first()
        assertEquals(2, contact.loanCount)
        assertEquals(2, contact.activeLoanCount)
        assertEquals(1, contact.overdueCount)
        assertEquals(LoanStatus.OVERDUE, contact.overallStatus)
        assertEquals(70_000.0, contact.totalPrincipal, 0.01)
        assertEquals(10_000.0, contact.totalPaid, 0.01)
        assertEquals(68_000.0, contact.totalRemaining, 0.01)

        val portfolio = LoanCalculator.summarizePortfolio(listOf(loan1, loan2), groups)
        assertEquals(1, portfolio.activeBorrowersCount)
        assertEquals(2, portfolio.activeLoansCount)

        val msg = LoanCalculator.buildContactReminderMessage(contact, inr)
        org.junit.Assert.assertTrue(msg.contains("Ramesh Kumar"))
        org.junit.Assert.assertTrue(msg.contains("2 active loan(s)"))
        org.junit.Assert.assertTrue(msg.contains("Loan 1:"))
        org.junit.Assert.assertTrue(msg.contains("Loan 2:"))
        org.junit.Assert.assertTrue(msg.contains("₹68,000"))
    }

    @Test
    fun borrowedAndLentStaySeparateAndSpreadCalculatesMargin() {
        val start = dateMillis(2026, Calendar.JANUARY, 1)
        val today = dateMillis(2026, Calendar.MARCH, 1)
        val key = LoanCalculator.computeContactKey("Mahesh Patel", "9876500000")
        val inr = SupportedCurrencies.fromCode("INR")

        val lentLoan = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(
                borrower = BorrowerEntity(
                    id = 31L,
                    name = "Mahesh Patel",
                    phone = "9876500000",
                    contactKey = key,
                    direction = "LENT",
                    principalAmount = 100_000.0,
                    annualInterestRate = 18.0,
                    tenureMonths = 12,
                    startDateMillis = start,
                ),
                payments = emptyList(),
            ),
            todayMillis = today,
        )
        val borrowedLoan = LoanCalculator.summarizeBorrower(
            BorrowerWithPayments(
                borrower = BorrowerEntity(
                    id = 32L,
                    name = "Mahesh Patel",
                    phone = "9876500000",
                    contactKey = key,
                    direction = "BORROWED",
                    principalAmount = 100_000.0,
                    annualInterestRate = 12.0,
                    tenureMonths = 12,
                    startDateMillis = start,
                ),
                payments = emptyList(),
            ),
            todayMillis = today,
        )

        assertEquals(LoanDirection.LENT, lentLoan.direction)
        assertEquals(LoanDirection.BORROWED, borrowedLoan.direction)

        val groups = LoanCalculator.groupByContact(listOf(lentLoan, borrowedLoan))
        assertEquals(2, groups.size)

        val spread = LoanCalculator.computeSpread(listOf(lentLoan, borrowedLoan))
        org.junit.Assert.assertTrue(spread.hasBothSides)
        assertEquals(18.0, spread.avgLentRate, 0.01)
        assertEquals(12.0, spread.avgBorrowedRate, 0.01)
        assertEquals(6.0, spread.rateSpread, 0.01)
        assertEquals(6_000.0, spread.netInterestSpread, 0.01)

        val msg = LoanCalculator.buildReminderMessage(borrowedLoan, inr)
        org.junit.Assert.assertTrue(msg.contains("my repayment update"))
        org.junit.Assert.assertTrue(msg.contains("Total repaid"))
    }
}
