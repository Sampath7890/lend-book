package com.example.domain

import com.example.data.BorrowerWithPayments
import com.example.data.CurrencyOption
import com.example.data.PaymentEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

enum class InterestType(val label: String, val shortLabel: String) {
    SIMPLE("Simple Flat", "Simple"),
    COMPOUND("Compound", "Compound");

    companion object {
        fun fromStorage(raw: String?): InterestType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SIMPLE
        }
    }
}

enum class InterestMode(val label: String, val shortLabel: String, val description: String) {
    FIXED(
        label = "Fixed Tenure",
        shortLabel = "Fixed",
        description = "Same interest for the full tenure",
    ),
    REDUCING(
        label = "Reducing Balance",
        shortLabel = "Reducing",
        description = "Early payments lower remaining interest",
    );

    companion object {
        fun fromStorage(raw: String?): InterestMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FIXED
        }
    }
}

enum class LoanStatus(val label: String) {
    ACTIVE("Active"),
    DUE_SOON("Due Soon"),
    OVERDUE("Overdue"),
    SETTLED("Settled"),
}

enum class LoanFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DUE_SOON("Due Soon"),
    OVERDUE("Overdue"),
    SETTLED("Settled"),
}

enum class LoanDirection(val label: String, val personSingular: String) {
    LENT("Lent", "Borrower"),
    BORROWED("Borrowed", "Lender");

    companion object {
        fun fromStorage(raw: String?): LoanDirection {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LENT
        }
    }
}

data class SpreadSummary(
    val lentPrincipal: Double = 0.0,
    val borrowedPrincipal: Double = 0.0,
    val lentInterest: Double = 0.0,
    val borrowedInterest: Double = 0.0,
    val avgLentRate: Double = 0.0,
    val avgBorrowedRate: Double = 0.0,
) {
    val hasBothSides: Boolean get() = lentPrincipal > 0.0 && borrowedPrincipal > 0.0
    val netInterestSpread: Double get() = lentInterest - borrowedInterest
    val rateSpread: Double get() = avgLentRate - avgBorrowedRate
}

data class BorrowerLoanSummary(
    val id: Long,
    val contactKey: String,
    val direction: LoanDirection,
    val name: String,
    val phone: String,
    val principalAmount: Double,
    val annualInterestRate: Double,
    val interestType: InterestType,
    val interestMode: InterestMode,
    val tenureMonths: Int,
    val startDateMillis: Long,
    val dueDateMillis: Long,
    val totalDaysInTenure: Int,
    val daysElapsed: Int,
    val daysLeft: Int,
    val totalInterest: Double,
    val fixedBaselineInterest: Double,
    val interestSaved: Double,
    val totalPayable: Double,
    val totalPaid: Double,
    val remainingBalance: Double,
    val outstandingPrincipal: Double,
    val tenureProgress: Float,
    val repaymentProgress: Float,
    val status: LoanStatus,
    val notes: String,
    val paymentsSortedDesc: List<PaymentEntity>,
) {
    val initialLetter: String
        get() = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    val groupHeader: String
        get() {
            val ch = name.trim().firstOrNull()?.uppercaseChar() ?: return "#"
            return if (ch in 'A'..'Z') ch.toString() else "#"
        }
}

data class ContactGroupSummary(
    val contactKey: String,
    val direction: LoanDirection,
    val name: String,
    val phone: String,
    val loans: List<BorrowerLoanSummary>,
) {
    val loanCount: Int get() = loans.size
    val activeLoans: List<BorrowerLoanSummary> get() = loans.filter { it.status != LoanStatus.SETTLED }
    val activeLoanCount: Int get() = activeLoans.size
    val totalPrincipal: Double get() = loans.sumOf { it.principalAmount }
    val totalPayable: Double get() = loans.sumOf { it.totalPayable }
    val totalPaid: Double get() = loans.sumOf { it.totalPaid }
    val totalRemaining: Double get() = loans.sumOf { it.remainingBalance }
    val overdueCount: Int get() = loans.count { it.status == LoanStatus.OVERDUE }
    val dueSoonCount: Int get() = loans.count { it.status == LoanStatus.DUE_SOON }

    val overallStatus: LoanStatus
        get() = when {
            activeLoanCount == 0 -> LoanStatus.SETTLED
            overdueCount > 0 -> LoanStatus.OVERDUE
            dueSoonCount > 0 -> LoanStatus.DUE_SOON
            else -> LoanStatus.ACTIVE
        }

    val soonestDueLoan: BorrowerLoanSummary
        get() = activeLoans.minByOrNull { it.daysLeft } ?: loans.first()

    val averageRepaymentProgress: Float
        get() = if (totalPayable <= 0.0) 1f else (totalPaid / totalPayable).coerceIn(0.0, 1.0).toFloat()

    val groupHeader: String
        get() {
            val ch = name.trim().firstOrNull()?.uppercaseChar() ?: return "#"
            return if (ch in 'A'..'Z') ch.toString() else "#"
        }
}

data class PortfolioSummary(
    val totalCurrentlyLentOut: Double = 0.0,
    val totalLentOutPrincipal: Double = 0.0,
    val totalInterestAmount: Double = 0.0,
    val totalAmountWithInterest: Double = 0.0,
    val totalRemainingWithInterest: Double = 0.0,
    val totalCollected: Double = 0.0,
    val activeBorrowersCount: Int = 0,
    val activeLoansCount: Int = 0,
    val dueSoonCount: Int = 0,
    val overdueCount: Int = 0,
    val settledCount: Int = 0,
)

object LoanCalculator {
    private const val DAY_MS = 86_400_000L

    fun computeContactKey(name: String, phone: String): String {
        val cleanName = name.trim().lowercase(Locale.ROOT)
        val cleanPhone = phone.trim()
        return "$cleanName|$cleanPhone"
    }

    fun startOfDayMillis(timeMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            this.timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun computeDueDateMillis(startDateMillis: Long, tenureMonths: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(startDateMillis)
            add(Calendar.MONTH, tenureMonths.coerceAtLeast(1))
        }
        return cal.timeInMillis
    }

    fun daysBetween(fromMillis: Long, toMillis: Long): Int {
        val start = startOfDayMillis(fromMillis)
        val end = startOfDayMillis(toMillis)
        return ((end - start).toDouble() / DAY_MS.toDouble()).roundToLong().toInt()
    }

    fun computeSimpleInterest(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int,
    ): Double {
        if (principal <= 0.0 || annualInterestRatePercent <= 0.0 || tenureMonths <= 0) return 0.0
        return principal * (annualInterestRatePercent / 100.0) * (tenureMonths / 12.0)
    }

    fun computeCompoundInterest(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int,
    ): Double {
        if (principal <= 0.0 || annualInterestRatePercent <= 0.0 || tenureMonths <= 0) return 0.0
        val years = tenureMonths / 12.0
        val amount = principal * (1.0 + (annualInterestRatePercent / 100.0)).pow(years)
        return (amount - principal).coerceAtLeast(0.0)
    }

    fun computeInterest(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int,
        interestType: InterestType,
    ): Double {
        return when (interestType) {
            InterestType.SIMPLE -> computeSimpleInterest(principal, annualInterestRatePercent, tenureMonths)
            InterestType.COMPOUND -> computeCompoundInterest(principal, annualInterestRatePercent, tenureMonths)
        }
    }

    /**
     * Computes reducing-balance interest across the agreed fixed tenure by stepping through
     * chronological payments inside [startDateMillis, dueDateMillis].
     * Uses exact calendar fraction (segmentDays / totalTenureDays) * tenureYears so that when
     * no early payments are made, the result matches FIXED interest identically.
     */
    fun computeReducingInterest(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int,
        startDateMillis: Long,
        dueDateMillis: Long,
        interestType: InterestType,
        payments: List<PaymentEntity>,
    ): Double {
        if (principal <= 0.0 || annualInterestRatePercent <= 0.0 || tenureMonths <= 0) return 0.0
        val startDay = startOfDayMillis(startDateMillis)
        val dueDay = startOfDayMillis(dueDateMillis)
        val totalDays = max(1, daysBetween(startDay, dueDay))
        val tenureYears = tenureMonths / 12.0

        val relevantPayments = payments
            .filter { it.amount > 0.0 && startOfDayMillis(it.paymentDateMillis) < dueDay }
            .sortedWith(compareBy<PaymentEntity> { startOfDayMillis(it.paymentDateMillis) }.thenBy { it.createdAtMillis })

        if (relevantPayments.isEmpty()) {
            return computeInterest(principal, annualInterestRatePercent, tenureMonths, interestType)
        }

        var remainingPrincipal = principal
        var cursorDay = startDay
        var accruedInterest = 0.0

        for (payment in relevantPayments) {
            val payDay = startOfDayMillis(payment.paymentDateMillis).coerceIn(startDay, dueDay)
            val segDays = daysBetween(cursorDay, payDay)
            if (segDays > 0 && remainingPrincipal > 0.0) {
                val segYears = (segDays.toDouble() / totalDays.toDouble()) * tenureYears
                accruedInterest += when (interestType) {
                    InterestType.SIMPLE -> remainingPrincipal * (annualInterestRatePercent / 100.0) * segYears
                    InterestType.COMPOUND -> remainingPrincipal * ((1.0 + annualInterestRatePercent / 100.0).pow(segYears) - 1.0)
                }
                cursorDay = payDay
            }
            remainingPrincipal = (remainingPrincipal - payment.amount).coerceAtLeast(0.0)
        }

        val tailDays = daysBetween(cursorDay, dueDay)
        if (tailDays > 0 && remainingPrincipal > 0.0) {
            val tailYears = (tailDays.toDouble() / totalDays.toDouble()) * tenureYears
            accruedInterest += when (interestType) {
                InterestType.SIMPLE -> remainingPrincipal * (annualInterestRatePercent / 100.0) * tailYears
                InterestType.COMPOUND -> remainingPrincipal * ((1.0 + annualInterestRatePercent / 100.0).pow(tailYears) - 1.0)
            }
        }

        return accruedInterest.coerceAtLeast(0.0)
    }

    fun summarizeBorrower(
        record: BorrowerWithPayments,
        todayMillis: Long = System.currentTimeMillis(),
    ): BorrowerLoanSummary {
        val b = record.borrower
        val startDay = startOfDayMillis(b.startDateMillis)
        val dueDay = computeDueDateMillis(startDay, b.tenureMonths)
        val totalDays = max(1, daysBetween(startDay, dueDay))
        val elapsed = daysBetween(startDay, todayMillis).coerceAtLeast(0)
        val daysLeft = daysBetween(todayMillis, dueDay)

        val resolvedInterestType = InterestType.fromStorage(b.interestType)
        val resolvedInterestMode = InterestMode.fromStorage(b.interestMode)
        val fixedBaselineInterest = computeInterest(
            principal = b.principalAmount,
            annualInterestRatePercent = b.annualInterestRate,
            tenureMonths = b.tenureMonths,
            interestType = resolvedInterestType,
        )
        val totalInterest = if (resolvedInterestMode == InterestMode.REDUCING) {
            computeReducingInterest(
                principal = b.principalAmount,
                annualInterestRatePercent = b.annualInterestRate,
                tenureMonths = b.tenureMonths,
                startDateMillis = startDay,
                dueDateMillis = dueDay,
                interestType = resolvedInterestType,
                payments = record.payments,
            )
        } else {
            fixedBaselineInterest
        }
        val interestSaved = (fixedBaselineInterest - totalInterest).coerceAtLeast(0.0)
        val totalPayable = b.principalAmount + totalInterest

        val sortedPayments = record.payments.sortedWith(
            compareByDescending<PaymentEntity> { it.paymentDateMillis }
                .thenByDescending { it.createdAtMillis }
        )
        val totalPaid = sortedPayments.sumOf { it.amount }
        val remainingBalance = (totalPayable - totalPaid).coerceAtLeast(0.0)
        val outstandingPrincipal = (b.principalAmount - totalPaid).coerceAtLeast(0.0)

        val status = when {
            remainingBalance <= 0.01 -> LoanStatus.SETTLED
            daysLeft < 0 -> LoanStatus.OVERDUE
            daysLeft <= 30 -> LoanStatus.DUE_SOON
            else -> LoanStatus.ACTIVE
        }

        val tenureProgress = if (status == LoanStatus.SETTLED) {
            1f
        } else {
            (elapsed.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
        }

        val repaymentProgress = if (totalPayable <= 0.0) {
            1f
        } else {
            (totalPaid / totalPayable).coerceIn(0.0, 1.0).toFloat()
        }

        val resolvedContactKey = b.contactKey.ifBlank { computeContactKey(b.name, b.phone) }
        val resolvedDirection = LoanDirection.fromStorage(b.direction)

        return BorrowerLoanSummary(
            id = b.id,
            contactKey = resolvedContactKey,
            direction = resolvedDirection,
            name = b.name,
            phone = b.phone,
            principalAmount = b.principalAmount,
            annualInterestRate = b.annualInterestRate,
            interestType = resolvedInterestType,
            interestMode = resolvedInterestMode,
            tenureMonths = b.tenureMonths,
            startDateMillis = startDay,
            dueDateMillis = dueDay,
            totalDaysInTenure = totalDays,
            daysElapsed = elapsed,
            daysLeft = daysLeft,
            totalInterest = totalInterest,
            fixedBaselineInterest = fixedBaselineInterest,
            interestSaved = interestSaved,
            totalPayable = totalPayable,
            totalPaid = totalPaid,
            remainingBalance = remainingBalance,
            outstandingPrincipal = outstandingPrincipal,
            tenureProgress = tenureProgress,
            repaymentProgress = repaymentProgress,
            status = status,
            notes = b.notes,
            paymentsSortedDesc = sortedPayments,
        )
    }

    fun groupByContact(loans: List<BorrowerLoanSummary>): List<ContactGroupSummary> {
        return loans
            .groupBy { it.direction to it.contactKey }
            .map { (pair, groupLoans) ->
                val (direction, key) = pair
                val ordered = groupLoans.sortedWith(
                    compareBy<BorrowerLoanSummary> { it.status == LoanStatus.SETTLED }
                        .thenBy { it.daysLeft }
                )
                val primary = ordered.first()
                ContactGroupSummary(
                    contactKey = key,
                    direction = direction,
                    name = primary.name,
                    phone = primary.phone.ifBlank { ordered.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty() },
                    loans = ordered,
                )
            }
            .sortedBy { it.name.trim().lowercase(Locale.ROOT) }
    }

    fun computeSpread(allLoans: List<BorrowerLoanSummary>): SpreadSummary {
        val activeLent = allLoans.filter { it.direction == LoanDirection.LENT && it.status != LoanStatus.SETTLED }
        val activeBorrowed = allLoans.filter { it.direction == LoanDirection.BORROWED && it.status != LoanStatus.SETTLED }

        val lentPrincipal = activeLent.sumOf { it.principalAmount }
        val borrowedPrincipal = activeBorrowed.sumOf { it.principalAmount }
        val lentInterest = activeLent.sumOf { it.totalInterest }
        val borrowedInterest = activeBorrowed.sumOf { it.totalInterest }

        val avgLentRate = if (lentPrincipal > 0.0) {
            activeLent.sumOf { it.principalAmount * it.annualInterestRate } / lentPrincipal
        } else {
            0.0
        }
        val avgBorrowedRate = if (borrowedPrincipal > 0.0) {
            activeBorrowed.sumOf { it.principalAmount * it.annualInterestRate } / borrowedPrincipal
        } else {
            0.0
        }

        return SpreadSummary(
            lentPrincipal = lentPrincipal,
            borrowedPrincipal = borrowedPrincipal,
            lentInterest = lentInterest,
            borrowedInterest = borrowedInterest,
            avgLentRate = avgLentRate,
            avgBorrowedRate = avgBorrowedRate,
        )
    }

    fun summarizePortfolio(
        borrowers: List<BorrowerLoanSummary>,
        contactGroups: List<ContactGroupSummary> = groupByContact(borrowers),
    ): PortfolioSummary {
        var currentlyLentOut = 0.0
        var totalPrincipal = 0.0
        var totalInterest = 0.0
        var totalAmount = 0.0
        var remainingWithInterest = 0.0
        var collected = 0.0
        var activeLoans = 0
        var dueSoon = 0
        var overdue = 0
        var settled = 0

        for (b in borrowers) {
            collected += b.totalPaid
            if (b.status != LoanStatus.SETTLED) {
                activeLoans++
                currentlyLentOut += b.outstandingPrincipal
                totalPrincipal += b.principalAmount
                totalInterest += b.totalInterest
                totalAmount += b.totalPayable
                remainingWithInterest += b.remainingBalance
            }
            when (b.status) {
                LoanStatus.DUE_SOON -> dueSoon++
                LoanStatus.OVERDUE -> overdue++
                LoanStatus.SETTLED -> settled++
                LoanStatus.ACTIVE -> Unit
            }
        }

        val activeContacts = contactGroups.count { it.activeLoanCount > 0 }

        return PortfolioSummary(
            totalCurrentlyLentOut = currentlyLentOut,
            totalLentOutPrincipal = totalPrincipal,
            totalInterestAmount = totalInterest,
            totalAmountWithInterest = totalAmount,
            totalRemainingWithInterest = remainingWithInterest,
            totalCollected = collected,
            activeBorrowersCount = activeContacts,
            activeLoansCount = activeLoans,
            dueSoonCount = dueSoon,
            overdueCount = overdue,
            settledCount = settled,
        )
    }

    fun formatMoney(amount: Double, currency: CurrencyOption): String {
        val safeAmount = if (abs(amount) < 0.005) 0.0 else amount
        val hasDecimals = abs(safeAmount - safeAmount.roundToLong()) >= 0.005
        val formattedNumber = if (currency.code == "INR") {
            formatIndianNumber(safeAmount, hasDecimals)
        } else {
            val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = if (hasDecimals) 2 else 0
                maximumFractionDigits = if (hasDecimals) 2 else 0
            }
            formatter.format(safeAmount)
        }
        return "${currency.symbol}$formattedNumber"
    }

    private fun formatIndianNumber(amount: Double, hasDecimals: Boolean): String {
        val isNegative = amount < 0
        val absAmount = abs(amount)
        val raw = if (hasDecimals) {
            String.format(Locale.US, "%.2f", absAmount)
        } else {
            absAmount.roundToLong().toString()
        }
        val dotIndex = raw.indexOf('.')
        val integerPart = if (dotIndex >= 0) raw.substring(0, dotIndex) else raw
        val decimalPart = if (dotIndex >= 0) raw.substring(dotIndex) else ""

        val groupedInt = if (integerPart.length <= 3) {
            integerPart
        } else {
            val lastThree = integerPart.takeLast(3)
            val rest = integerPart.dropLast(3)
            val prefix = rest.reversed().chunked(2).joinToString(",").reversed()
            "$prefix,$lastThree"
        }
        return (if (isNegative) "-" else "") + groupedInt + decimalPart
    }

    fun formatRate(rate: Double): String {
        val clean = if (abs(rate - rate.roundToLong()) < 0.005) {
            rate.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.1f", rate)
        }
        return "$clean% / yr"
    }

    fun formatTenure(months: Int): String {
        return when {
            months <= 0 -> "—"
            months % 12 == 0 -> {
                val years = months / 12
                if (years == 1) "1 Year" else "$years Years"
            }
            months > 12 -> {
                val years = months / 12
                val rem = months % 12
                val yLabel = if (years == 1) "1 yr" else "$years yrs"
                val mLabel = if (rem == 1) "1 mo" else "$rem mos"
                "$yLabel $mLabel"
            }
            months == 1 -> "1 Month"
            else -> "$months Months"
        }
    }

    fun formatDaysLeftShort(summary: BorrowerLoanSummary): String {
        return when {
            summary.status == LoanStatus.SETTLED -> "Paid in full"
            summary.daysLeft < 0 -> {
                val overdueDays = abs(summary.daysLeft)
                if (overdueDays == 1) "Overdue 1 day" else "Overdue $overdueDays days"
            }
            summary.daysLeft == 0 -> "Due today"
            summary.daysLeft == 1 -> "1 day left"
            else -> "${summary.daysLeft} days left"
        }
    }

    fun formatDate(timeMillis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return formatter.format(Date(timeMillis))
    }

    fun buildReminderMessage(
        borrower: BorrowerLoanSummary,
        currency: CurrencyOption,
    ): String {
        val paidText = formatMoney(borrower.totalPaid, currency)
        val remainingText = formatMoney(borrower.remainingBalance, currency)
        val totalText = formatMoney(borrower.totalPayable, currency)
        val dueDateText = formatDate(borrower.dueDateMillis)
        val isBorrowed = borrower.direction == LoanDirection.BORROWED

        return if (borrower.status == LoanStatus.SETTLED) {
            if (isBorrowed) {
                "Hi ${borrower.name}, thank you! I have fully repaid the loan of $totalText (Total repaid: $paidText)."
            } else {
                "Hi ${borrower.name}, thank you! Your loan of $totalText is fully paid (Total paid: $paidText). No balance remaining."
            }
        } else {
            val daysStatus = when {
                borrower.daysLeft < 0 -> "${abs(borrower.daysLeft)} day(s) overdue (Due date: $dueDateText)"
                borrower.daysLeft == 0 -> "Due today ($dueDateText)"
                borrower.daysLeft == 1 -> "1 day left (Due date: $dueDateText)"
                else -> "${borrower.daysLeft} days left (Due date: $dueDateText)"
            }
            val header = if (isBorrowed) {
                "Hi ${borrower.name}, here is my repayment update:"
            } else {
                "Hi ${borrower.name}, here is your loan update:"
            }
            val paidLabel = if (isBorrowed) "Total repaid" else "Total paid"
            "$header\n" +
                "$paidLabel: $paidText\n" +
                "Remaining balance: $remainingText\n" +
                "Status: $daysStatus\n" +
                "Thank you!"
        }
    }

    fun buildContactReminderMessage(
        contact: ContactGroupSummary,
        currency: CurrencyOption,
    ): String {
        if (contact.loanCount == 1) {
            return buildReminderMessage(contact.loans.first(), currency)
        }
        val active = contact.activeLoans
        val isBorrowed = contact.direction == LoanDirection.BORROWED
        if (active.isEmpty()) {
            return if (isBorrowed) {
                "Hi ${contact.name}, thank you! All ${contact.loanCount} loans I borrowed are fully repaid (Total repaid: ${formatMoney(contact.totalPaid, currency)})."
            } else {
                "Hi ${contact.name}, thank you! All ${contact.loanCount} of your loans are fully settled (Total paid: ${formatMoney(contact.totalPaid, currency)})."
            }
        }
        val lines = StringBuilder()
        val header = if (isBorrowed) {
            "Hi ${contact.name}, here is my repayment summary for ${active.size} active loan(s):\n"
        } else {
            "Hi ${contact.name}, here is your summary for ${active.size} active loan(s):\n"
        }
        lines.append(header)
        active.forEachIndexed { idx, loan ->
            lines.append("Loan ${idx + 1}: Remaining ${formatMoney(loan.remainingBalance, currency)} • ${formatDaysLeftShort(loan)}\n")
        }
        val paidLabel = if (isBorrowed) "Total repaid" else "Total paid"
        lines.append("$paidLabel: ${formatMoney(contact.totalPaid, currency)}\n")
        lines.append("Total remaining: ${formatMoney(contact.totalRemaining, currency)}\n")
        lines.append("Thank you!")
        return lines.toString()
    }
}
