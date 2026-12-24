package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CurrencyOption
import com.example.domain.InterestType
import com.example.domain.LoanCalculator
import com.example.ui.theme.EmeraldHeroEnd
import com.example.ui.theme.EmeraldHeroStart
import com.example.ui.theme.WarmGold
import kotlin.math.abs
import kotlin.math.roundToLong

private data class CustomPaymentEntry(
    val id: Int,
    val amountText: String = "",
)

@Composable
fun InterestCalculatorScreen(
    currency: CurrencyOption,
    onLentClick: () -> Unit,
    onBorrowedClick: () -> Unit,
    onSummaryClick: () -> Unit,
    onCurrencyClick: () -> Unit,
) {
    BackHandler(onBack = onLentClick)

    var principalText by remember { mutableStateOf("50000") }
    var rateText by remember { mutableStateOf("12") }
    var tenureMonthsText by remember { mutableStateOf("12") }
    var interestType by remember { mutableStateOf(InterestType.SIMPLE) }

    var nextPaymentId by remember { mutableIntStateOf(1) }
    val customPayments = remember { mutableStateListOf<CustomPaymentEntry>() }

    val principal = principalText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val rate = rateText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val tenureMonths = tenureMonthsText.toIntOrNull()?.coerceAtLeast(0) ?: 0

    val simpleInterest = LoanCalculator.computeSimpleInterest(principal, rate, tenureMonths)
    val compoundInterest = LoanCalculator.computeCompoundInterest(principal, rate, tenureMonths)
    val activeInterest = if (interestType == InterestType.SIMPLE) simpleInterest else compoundInterest
    val totalGrossPayable = principal + activeInterest

    val paymentAmounts = customPayments.map { it.amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0 }
    val validPaymentsCount = paymentAmounts.count { it > 0.0 }
    val totalPaid = paymentAmounts.sum()
    val remainingToBePaid = (totalGrossPayable - totalPaid).coerceAtLeast(0.0)
    val overpaidAmount = (totalPaid - totalGrossPayable).coerceAtLeast(0.0)
    val repaymentProgress = if (totalGrossPayable > 0.0) {
        (totalPaid / totalGrossPayable).coerceIn(0.0, 1.0).toFloat()
    } else {
        0f
    }
    val dueDateMillis = if (tenureMonths > 0) {
        LoanCalculator.computeDueDateMillis(System.currentTimeMillis(), tenureMonths)
    } else {
        System.currentTimeMillis()
    }
    val interestDiff = abs(compoundInterest - simpleInterest)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            LendBookBottomBar(
                selectedTab = BottomNavTab.CALCULATOR,
                onLentClick = onLentClick,
                onBorrowedClick = onBorrowedClick,
                onSummaryClick = onSummaryClick,
                onCalculatorClick = {},
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Interest Calculator",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "Simple Flat & Compound returns",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                principalText = "50000"
                                rateText = "12"
                                tenureMonthsText = "12"
                                interestType = InterestType.SIMPLE
                                customPayments.clear()
                                nextPaymentId = 1
                            },
                            modifier = Modifier.testTag("calculator_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset calculator",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Surface(
                            onClick = onCurrencyClick,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CurrencyExchange,
                                    contentDescription = stringResource(R.string.cd_currency_settings),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = currency.code,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Live Results Hero Card
                CalculatorResultCard(
                    interestType = interestType,
                    principal = principal,
                    interest = activeInterest,
                    totalGrossPayable = totalGrossPayable,
                    totalPaid = totalPaid,
                    paymentsCount = validPaymentsCount,
                    remainingBalance = remainingToBePaid,
                    overpaidAmount = overpaidAmount,
                    repaymentProgress = repaymentProgress,
                    tenureMonths = tenureMonths,
                    dueDateMillis = dueDateMillis,
                    currency = currency,
                )

                // Comparison Tip (when difference exists)
                if (interestDiff >= 1.0 && tenureMonths > 0) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (interestType == InterestType.COMPOUND) {
                                    "Compound earns ${LoanCalculator.formatMoney(interestDiff, currency)} more than Simple Flat over ${LoanCalculator.formatTenure(tenureMonths)}."
                                } else {
                                    "Simple Flat is ${LoanCalculator.formatMoney(interestDiff, currency)} less than Compound over ${LoanCalculator.formatTenure(tenureMonths)}."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }

                // Interest Type & Loan Inputs Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Loan Parameters",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )

                        // Simple Flat vs Compound Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            InterestType.entries.forEach { type ->
                                val selected = interestType == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { interestType = type },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("calc_interest_type_${type.name.lowercase()}"),
                                    label = {
                                        Text(
                                            text = type.label,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = principalText,
                            onValueChange = { principalText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Principal Amount (${currency.symbol.trim()})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calc_principal_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = rateText,
                                onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Interest % / yr") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("calc_rate_input"),
                            )
                            OutlinedTextField(
                                value = tenureMonthsText,
                                onValueChange = { tenureMonthsText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Tenure (Months)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("calc_tenure_input"),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                3 to "3M",
                                6 to "6M",
                                12 to "1 Year",
                                24 to "2 Years",
                                36 to "3 Years",
                            ).forEach { (months, label) ->
                                FilterChip(
                                    selected = tenureMonths == months,
                                    onClick = { tenureMonthsText = months.toString() },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    label = { Text(label) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Custom Payments Made Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Payments Made",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Text(
                                    text = "Add different payment amounts individually",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                            if (customPayments.isNotEmpty()) {
                                TextButton(
                                    onClick = { customPayments.clear() },
                                    modifier = Modifier.testTag("calc_clear_payments_button"),
                                ) {
                                    Text("Clear")
                                }
                            }
                        }

                        if (customPayments.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Text(
                                    text = "No payments added yet. Tap Add Payment below to enter each amount paid.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        } else {
                            customPayments.forEachIndexed { index, entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = entry.amountText,
                                        onValueChange = { updated ->
                                            val cleaned = updated.filter { ch -> ch.isDigit() || ch == '.' }
                                            customPayments[index] = entry.copy(amountText = cleaned)
                                        },
                                        label = { Text("Payment #${index + 1} (${currency.symbol.trim()})") },
                                        placeholder = { Text("e.g., 5000") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("calc_custom_payment_input_${index + 1}"),
                                    )
                                    IconButton(
                                        onClick = { customPayments.removeAt(index) },
                                        modifier = Modifier.testTag("calc_remove_payment_${index + 1}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove payment #${index + 1}",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                customPayments.add(CustomPaymentEntry(id = nextPaymentId++))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calc_add_payment_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = "Add Payment",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        if (customPayments.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Total Paid ($validPaymentsCount ${if (validPaymentsCount == 1) "payment" else "payments"})",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                                Text(
                                    text = LoanCalculator.formatMoney(totalPaid, currency),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    modifier = Modifier.testTag("calc_total_paid_subtotal"),
                                )
                            }
                        }
                    }
                }

                // Exact Simple Summary Card
                SimpleSummaryBreakdownCard(
                    interestType = interestType,
                    rate = rate,
                    principal = principal,
                    interest = activeInterest,
                    totalGrossPayable = totalGrossPayable,
                    paymentAmounts = paymentAmounts,
                    validPaymentsCount = validPaymentsCount,
                    totalPaid = totalPaid,
                    remainingToBePaid = remainingToBePaid,
                    overpaidAmount = overpaidAmount,
                    currency = currency,
                )

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun CalculatorResultCard(
    interestType: InterestType,
    principal: Double,
    interest: Double,
    totalGrossPayable: Double,
    totalPaid: Double,
    paymentsCount: Int,
    remainingBalance: Double,
    overpaidAmount: Double,
    repaymentProgress: Float,
    tenureMonths: Int,
    dueDateMillis: Long,
    currency: CurrencyOption,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calculator_result_card"),
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 6.dp,
        color = EmeraldHeroStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(colors = listOf(EmeraldHeroStart, EmeraldHeroEnd))
                ),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.height * 0.85f,
                    center = Offset(size.width * 0.92f, size.height * 0.14f),
                )
                drawCircle(
                    color = WarmGold.copy(alpha = 0.18f),
                    radius = size.height * 0.55f,
                    center = Offset(size.width * 0.92f, size.height * 0.14f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                tint = WarmGold,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Text(
                            text = "Total Amount to be Paid",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White.copy(alpha = 0.86f),
                            ),
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = interestType.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = LoanCalculator.formatMoney(remainingBalance, currency),
                    style = MaterialTheme.typography.displayLarge.copy(
                        color = Color.White,
                        fontSize = 38.sp,
                        lineHeight = 42.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("calc_primary_result"),
                )

                if (overpaidAmount > 0.01) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Overpaid by ${LoanCalculator.formatMoney(overpaidAmount, currency)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFA7F3D0),
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                if (totalPaid > 0.0 && totalGrossPayable > 0.0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { repaymentProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Color(0xFFA7F3D0),
                        trackColor = Color.White.copy(alpha = 0.2f),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${(repaymentProgress * 100).roundToLong()}% paid • $paymentsCount ${if (paymentsCount == 1) "payment" else "payments"}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.78f),
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.8.dp, color = Color.White.copy(alpha = 0.16f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CalcMetric(
                        label = "Amount Lent",
                        value = LoanCalculator.formatMoney(principal, currency),
                        modifier = Modifier.weight(1f),
                    )
                    CalcMetric(
                        label = "Interest",
                        value = LoanCalculator.formatMoney(interest, currency),
                        valueColor = Color(0xFFFDE68A),
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CalcMetric(
                        label = "Total w/ Interest",
                        value = LoanCalculator.formatMoney(totalGrossPayable, currency),
                        modifier = Modifier.weight(1f),
                    )
                    CalcMetric(
                        label = "Paid Amounts ($paymentsCount)",
                        value = LoanCalculator.formatMoney(totalPaid, currency),
                        valueColor = Color(0xFFA7F3D0),
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (tenureMonths > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Tenure: ${LoanCalculator.formatTenure(tenureMonths)} • Ends ${LoanCalculator.formatDate(dueDateMillis)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.72f),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleSummaryBreakdownCard(
    interestType: InterestType,
    rate: Double,
    principal: Double,
    interest: Double,
    totalGrossPayable: Double,
    paymentAmounts: List<Double>,
    validPaymentsCount: Int,
    totalPaid: Double,
    remainingToBePaid: Double,
    overpaidAmount: Double,
    currency: CurrencyOption,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calc_simple_summary_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Simple Summary",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SummaryBreakdownRow(
                label = "Amount Lent",
                value = LoanCalculator.formatMoney(principal, currency),
            )
            SummaryBreakdownRow(
                label = "Interest (${interestType.label} • ${LoanCalculator.formatRate(rate)})",
                value = "+ ${LoanCalculator.formatMoney(interest, currency)}",
            )
            SummaryBreakdownRow(
                label = "Total (Lent + Interest)",
                value = LoanCalculator.formatMoney(totalGrossPayable, currency),
                isEmphasized = true,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SummaryBreakdownRow(
                label = "Paid Amounts ($validPaymentsCount ${if (validPaymentsCount == 1) "payment" else "payments"})",
                value = if (totalPaid > 0.0) {
                    "− ${LoanCalculator.formatMoney(totalPaid, currency)}"
                } else {
                    LoanCalculator.formatMoney(0.0, currency)
                },
                valueColor = if (totalPaid > 0.0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            // List each entered non-zero custom payment for exact transparency
            paymentAmounts.forEachIndexed { idx, amt ->
                if (amt > 0.0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Payment #${idx + 1}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Text(
                            text = LoanCalculator.formatMoney(amt, currency),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.2.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Total Amount to be Paid",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = LoanCalculator.formatMoney(remainingToBePaid, currency),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.testTag("calc_summary_remaining"),
                )
            }

            if (overpaidAmount > 0.01) {
                Text(
                    text = "Fully covered • Overpaid by ${LoanCalculator.formatMoney(overpaidAmount, currency)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SummaryBreakdownRow(
    label: String,
    value: String,
    isEmphasized: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (isEmphasized) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = if (isEmphasized) FontWeight.SemiBold else FontWeight.Normal,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = valueColor,
                fontWeight = if (isEmphasized) FontWeight.Bold else FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun CalcMetric(
    label: String,
    value: String,
    valueColor: Color = Color.White,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White.copy(alpha = 0.72f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
