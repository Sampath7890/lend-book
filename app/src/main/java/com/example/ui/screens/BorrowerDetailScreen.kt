package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCard
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CurrencyOption
import com.example.data.PaymentEntity
import com.example.domain.BorrowerLoanSummary
import com.example.domain.ContactGroupSummary
import com.example.domain.InterestMode
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.domain.LoanStatus
import com.example.ui.components.ContactAvatar
import com.example.ui.components.LoanStatusBadge
import com.example.ui.components.MessageLauncher
import com.example.ui.theme.StatusDueSoonBg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledBg
import com.example.ui.theme.StatusSettledFg
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerDetailScreen(
    contact: ContactGroupSummary,
    selectedLoan: BorrowerLoanSummary,
    currency: CurrencyOption,
    onBack: () -> Unit,
    onSelectLoan: (Long) -> Unit,
    onAddAnotherLoan: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteLoan: () -> Unit,
    onRecordPayment: (amount: Double, dateMillis: Long, note: String) -> Unit,
    onDeletePayment: (PaymentEntity) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showPaymentSheet by remember { mutableStateOf(false) }
    var showDeleteLoanDialog by remember { mutableStateOf(false) }
    var paymentToDelete by remember { mutableStateOf<PaymentEntity?>(null) }

    val isBorrowed = contact.direction == LoanDirection.BORROWED

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            contact.loanCount > 1 && isBorrowed -> "Lender Loans"
                            contact.loanCount > 1 -> "Contact Loans"
                            isBorrowed -> "Lender Details"
                            else -> "Borrower Details"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.testTag("detail_edit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_borrower),
                        )
                    }
                    IconButton(
                        onClick = { showDeleteLoanDialog = true },
                        modifier = Modifier.testTag("detail_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_borrower),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Contact Hero Header
                item(key = "hero") {
                    ContactHeroCard(
                        contact = contact,
                        onCallClick = {
                            if (contact.phone.isNotBlank()) {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}"))
                                context.startActivity(intent)
                            }
                        },
                        onMessageClick = {
                            MessageLauncher.sendCustomContactMessage(
                                context = context,
                                contact = contact,
                                currency = currency,
                            )
                        },
                        onAddLoanClick = onAddAnotherLoan,
                    )
                }

                // Multi-loan Combined Summary & Switcher
                if (contact.loanCount > 1) {
                    item(key = "combined_summary") {
                        CombinedContactSummaryCard(
                            contact = contact,
                            currency = currency,
                        )
                    }
                    item(key = "loan_switcher") {
                        LoanSwitcherRow(
                            loans = contact.loans,
                            selectedLoanId = selectedLoan.id,
                            currency = currency,
                            onSelectLoan = onSelectLoan,
                        )
                    }
                }

                // Remaining Balance & Payment Noter CTA
                item(key = "balance_card") {
                    BalanceAndRecordCard(
                        borrower = selectedLoan,
                        currency = currency,
                        onRecordPaymentClick = { showPaymentSheet = true },
                    )
                }

                // Countdown / Fixed Tenure Progress
                item(key = "countdown") {
                    TenureCountdownCard(borrower = selectedLoan)
                }

                // 2x2 Key Loan Terms Grid
                item(key = "terms_grid") {
                    LoanTermsGrid(borrower = selectedLoan, currency = currency)
                }

                // Optional Borrower Loan Note
                if (selectedLoan.notes.isNotBlank()) {
                    item(key = "loan_notes") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 1.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Notes,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "Loan Notes",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = selectedLoan.notes,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Payment History Header
                item(key = "history_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.payment_history_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                        )
                        Text(
                            text = "${selectedLoan.paymentsSortedDesc.size} ${if (selectedLoan.paymentsSortedDesc.size == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                if (selectedLoan.paymentsSortedDesc.isEmpty()) {
                    item(key = "no_payments") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.no_payments_yet),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = selectedLoan.paymentsSortedDesc,
                        key = { "payment_${it.id}" },
                        contentType = { "payment_row" },
                    ) { payment ->
                        PaymentHistoryRow(
                            payment = payment,
                            currency = currency,
                            onDeleteClick = { paymentToDelete = payment },
                        )
                    }
                }
            }
        }
    }

    if (showPaymentSheet) {
        RecordPaymentSheet(
            borrower = selectedLoan,
            currency = currency,
            isMultiLoan = contact.loanCount > 1,
            onDismiss = { showPaymentSheet = false },
            onSave = { amount, dateMillis, note ->
                onRecordPayment(amount, dateMillis, note)
                showPaymentSheet = false
            },
        )
    }

    if (showDeleteLoanDialog) {
        val isMulti = contact.loanCount > 1
        AlertDialog(
            onDismissRequest = { showDeleteLoanDialog = false },
            title = {
                Text(
                    when {
                        isMulti -> "Delete This Loan?"
                        isBorrowed -> "Delete Lender?"
                        else -> stringResource(R.string.delete_borrower_title)
                    }
                )
            },
            text = {
                Text(
                    when {
                        isMulti -> {
                            val otherCount = contact.loanCount - 1
                            val noteKind = if (isBorrowed) "repayment" else "payment"
                            "Delete the loan of ${LoanCalculator.formatMoney(selectedLoan.principalAmount, currency)} for ${contact.name} and its $noteKind notes? Their other $otherCount ${if (otherCount == 1) "loan" else "loans"} will be kept."
                        }
                        isBorrowed -> "Delete ${contact.name} and all recorded repayments? This cannot be undone."
                        else -> stringResource(R.string.delete_borrower_message, contact.name)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteLoanDialog = false
                        onDeleteLoan()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteLoanDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    paymentToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { paymentToDelete = null },
            title = { Text(stringResource(R.string.delete_payment_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_payment_message,
                        LoanCalculator.formatMoney(target.amount, currency),
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        paymentToDelete = null
                        onDeletePayment(target)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { paymentToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ContactHeroCard(
    contact: ContactGroupSummary,
    onCallClick: () -> Unit,
    onMessageClick: () -> Unit,
    onAddLoanClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ContactAvatar(
                name = contact.name,
                size = 76.dp,
                fontSize = 32.sp,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = contact.name,
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Center,
            )
            if (contact.phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = contact.phone,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LoanStatusBadge(status = contact.overallStatus)

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (contact.phone.isNotBlank()) {
                    OutlinedButton(
                        onClick = onCallClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("call_borrower_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_call))
                    }
                }
                OutlinedButton(
                    onClick = onMessageClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("message_borrower_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Message,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send Update")
                }
                OutlinedButton(
                    onClick = onAddLoanClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_another_loan_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Loan")
                }
            }
        }
    }
}

@Composable
private fun CombinedContactSummaryCard(
    contact: ContactGroupSummary,
    currency: CurrencyOption,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("combined_contact_summary_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Total Remaining",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = LoanCalculator.formatMoney(contact.totalRemaining, currency),
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (contact.direction == LoanDirection.BORROWED) "Total Repaid" else "Total Paid",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = LoanCalculator.formatMoney(contact.totalPaid, currency),
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = StatusSettledFg,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${contact.loanCount} Loans",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${contact.activeLoanCount} active",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LoanSwitcherRow(
    loans: List<BorrowerLoanSummary>,
    selectedLoanId: Long,
    currency: CurrencyOption,
    onSelectLoan: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        loans.forEachIndexed { index, loan ->
            val isSelected = loan.id == selectedLoanId
            val dotColor = when (loan.status) {
                LoanStatus.OVERDUE -> StatusOverdueFg
                LoanStatus.DUE_SOON -> StatusDueSoonFg
                LoanStatus.SETTLED -> StatusSettledFg
                LoanStatus.ACTIVE -> MaterialTheme.colorScheme.primary
            }
            FilterChip(
                selected = isSelected,
                onClick = { onSelectLoan(loan.id) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("loan_switcher_chip_${loan.id}"),
                shape = RoundedCornerShape(12.dp),
                leadingIcon = {
                    if (loan.status == LoanStatus.SETTLED) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = dotColor,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                },
                label = {
                    Text(
                        text = "Loan #${index + 1} • ${LoanCalculator.formatMoney(loan.principalAmount, currency)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun BalanceAndRecordCard(
    borrower: BorrowerLoanSummary,
    currency: CurrencyOption,
    onRecordPaymentClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (borrower.status == LoanStatus.SETTLED) {
                            "Loan Settled"
                        } else {
                            "Remaining Balance"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = LoanCalculator.formatMoney(borrower.remainingBalance, currency),
                        style = MaterialTheme.typography.displayMedium.copy(
                            color = if (borrower.status == LoanStatus.SETTLED) {
                                StatusSettledFg
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.testTag("detail_remaining_balance"),
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (borrower.direction == LoanDirection.BORROWED) "Repaid so far" else "Paid so far",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = LoanCalculator.formatMoney(borrower.totalPaid, currency),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = StatusSettledFg,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LinearProgressIndicator(
                progress = { borrower.repaymentProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${(borrower.repaymentProgress * 100).roundToLong()}% repaid",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Text(
                    text = "of ${LoanCalculator.formatMoney(borrower.totalPayable, currency)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }

            if (borrower.interestMode == InterestMode.REDUCING && borrower.interestSaved >= 1.0) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusSettledBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reducing_interest_saved_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Savings,
                            contentDescription = null,
                            tint = StatusSettledFg,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Early payments saved ${LoanCalculator.formatMoney(borrower.interestSaved, currency)} in interest",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = StatusSettledFg,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = onRecordPaymentClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("record_payment_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddCard,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (borrower.direction == LoanDirection.BORROWED) {
                        "Record Repayment"
                    } else {
                        stringResource(R.string.action_record_payment)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TenureCountdownCard(
    borrower: BorrowerLoanSummary,
) {
    val (bg, fg, icon) = when (borrower.status) {
        LoanStatus.OVERDUE -> Triple(StatusOverdueBg, StatusOverdueFg, Icons.Rounded.Schedule)
        LoanStatus.DUE_SOON -> Triple(StatusDueSoonBg, StatusDueSoonFg, Icons.Rounded.Schedule)
        LoanStatus.SETTLED -> Triple(StatusSettledBg, StatusSettledFg, Icons.Rounded.CheckCircle)
        LoanStatus.ACTIVE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Timelapse,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = bg,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(26.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            borrower.status == LoanStatus.SETTLED -> "Completed"
                            borrower.daysLeft < 0 -> "${abs(borrower.daysLeft)} days overdue"
                            borrower.daysLeft == 0 -> "Due today"
                            borrower.daysLeft == 1 -> "1 day left"
                            else -> "${borrower.daysLeft} days left"
                        },
                        style = MaterialTheme.typography.headlineMedium.copy(
                            color = fg,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.testTag("detail_days_left_text"),
                    )
                    Text(
                        text = "Flexible payments anytime within fixed ${LoanCalculator.formatTenure(borrower.tenureMonths).lowercase()} tenure",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = fg.copy(alpha = 0.82f),
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LinearProgressIndicator(
                progress = { borrower.tenureProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = fg,
                trackColor = Color.White.copy(alpha = 0.55f),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (borrower.direction == LoanDirection.BORROWED) {
                        "Borrowed ${LoanCalculator.formatDate(borrower.startDateMillis)}"
                    } else {
                        "Lent ${LoanCalculator.formatDate(borrower.startDateMillis)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = fg.copy(alpha = 0.85f)),
                )
                Text(
                    text = "Due ${LoanCalculator.formatDate(borrower.dueDateMillis)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = fg,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LoanTermsGrid(
    borrower: BorrowerLoanSummary,
    currency: CurrencyOption,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TermTile(
                icon = Icons.Rounded.Savings,
                label = if (borrower.direction == LoanDirection.BORROWED) "Principal Borrowed" else "Principal Lent",
                value = LoanCalculator.formatMoney(borrower.principalAmount, currency),
                sublabel = "Original amount",
                modifier = Modifier.weight(1f),
            )
            TermTile(
                icon = Icons.Rounded.Percent,
                label = "Interest Rate",
                value = LoanCalculator.formatRate(borrower.annualInterestRate),
                sublabel = "+${LoanCalculator.formatMoney(borrower.totalInterest, currency)} ${borrower.interestType.shortLabel.lowercase()} • ${borrower.interestMode.shortLabel.lowercase()}",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TermTile(
                icon = Icons.Rounded.CalendarMonth,
                label = "Fixed Tenure",
                value = LoanCalculator.formatTenure(borrower.tenureMonths),
                sublabel = "${borrower.totalDaysInTenure} total days",
                modifier = Modifier.weight(1f),
            )
            TermTile(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                label = "Total Payable",
                value = LoanCalculator.formatMoney(borrower.totalPayable, currency),
                sublabel = "Principal + interest",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TermTile(
    icon: ImageVector,
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun PaymentHistoryRow(
    payment: PaymentEntity,
    currency: CurrencyOption,
    onDeleteClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(StatusSettledBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = StatusSettledFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "+ ${LoanCalculator.formatMoney(payment.amount, currency)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = StatusSettledFg,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = LoanCalculator.formatDate(payment.paymentDateMillis) +
                        if (payment.note.isNotBlank()) " • ${payment.note}" else "",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("delete_payment_${payment.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_payment),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordPaymentSheet(
    borrower: BorrowerLoanSummary,
    currency: CurrencyOption,
    isMultiLoan: Boolean,
    onDismiss: () -> Unit,
    onSave: (amount: Double, dateMillis: Long, note: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableStateOf(LoanCalculator.startOfDayMillis(System.currentTimeMillis())) }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf<String?>(null) }

    val isBorrowed = borrower.direction == LoanDirection.BORROWED

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isBorrowed) "Record Repayment" else "Record Payment",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = when {
                    isMultiLoan -> "Loan ${LoanCalculator.formatMoney(borrower.principalAmount, currency)} (${borrower.name}) • Remaining ${LoanCalculator.formatMoney(borrower.remainingBalance, currency)}"
                    isBorrowed -> "To ${borrower.name} • Remaining ${LoanCalculator.formatMoney(borrower.remainingBalance, currency)}"
                    else -> "From ${borrower.name} • Remaining ${LoanCalculator.formatMoney(borrower.remainingBalance, currency)}"
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                    amountError = null
                },
                label = {
                    Text(
                        if (isBorrowed) {
                            "Amount Repaid (${currency.symbol.trim()})"
                        } else {
                            "Amount Received (${currency.symbol.trim()})"
                        }
                    )
                },
                isError = amountError != null,
                supportingText = amountError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_amount_input"),
            )

            // Quick fill chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (borrower.remainingBalance > 0.01) {
                    AssistChip(
                        onClick = {
                            val clean = if (abs(borrower.remainingBalance - borrower.remainingBalance.roundToLong()) < 0.005) {
                                borrower.remainingBalance.roundToLong().toString()
                            } else {
                                String.format(java.util.Locale.US, "%.2f", borrower.remainingBalance)
                            }
                            amountText = clean
                            amountError = null
                        },
                        label = { Text("Full Balance") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
                if (borrower.remainingBalance >= 200) {
                    val half = (borrower.remainingBalance / 2.0).roundToLong()
                    AssistChip(
                        onClick = {
                            amountText = half.toString()
                            amountError = null
                        },
                        label = { Text("Half (${LoanCalculator.formatMoney(half.toDouble(), currency)})") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
                listOf(1000, 5000).forEach { quick ->
                    AssistChip(
                        onClick = {
                            amountText = quick.toString()
                            amountError = null
                        },
                        label = { Text(LoanCalculator.formatMoney(quick.toDouble(), currency)) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
            }

            // Payment Date selector
            Surface(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Payment Date",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                    Text(
                        text = LoanCalculator.formatDate(selectedDateMillis),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Payment Note (optional)") },
                placeholder = { Text("e.g., Cash at shop, UPI transfer") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_note_input"),
            )

            // Quick note suggestions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Cash", "UPI", "Bank transfer", "Partial").forEach { tag ->
                    AssistChip(
                        onClick = { noteText = tag },
                        label = { Text(tag) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Button(
                onClick = {
                    val parsed = amountText.toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        amountError = "Enter an amount greater than 0"
                    } else {
                        onSave(parsed, selectedDateMillis, noteText)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_payment_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = if (isBorrowed) "Save Repayment" else stringResource(R.string.action_save_payment),
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            selectedDateMillis = LoanCalculator.startOfDayMillis(it)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
