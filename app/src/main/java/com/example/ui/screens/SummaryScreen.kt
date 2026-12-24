package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CurrencyOption
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.domain.LoanStatus
import com.example.domain.SpreadSummary
import com.example.ui.LendBookUiState
import com.example.ui.components.SpreadSummaryChartCard
import com.example.ui.theme.EmeraldHeroEnd
import com.example.ui.theme.EmeraldHeroStart
import com.example.ui.theme.StatusActiveFg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledFg
import com.example.ui.theme.WarmGold
import java.util.Locale

@Composable
fun SummaryScreen(
    uiState: LendBookUiState,
    onLentClick: () -> Unit,
    onBorrowedClick: () -> Unit,
    onCalculatorClick: () -> Unit,
    onCurrencyClick: () -> Unit,
    onBackupClick: () -> Unit,
    onAddLentClick: () -> Unit,
    onAddBorrowedClick: () -> Unit,
) {
    BackHandler(onBack = onLentClick)

    val spread = uiState.spreadSummary
    val activeLentLoans = remember(uiState.allLoans) {
        uiState.allLoans.filter { it.direction == LoanDirection.LENT && it.status != LoanStatus.SETTLED }
    }
    val activeBorrowedLoans = remember(uiState.allLoans) {
        uiState.allLoans.filter { it.direction == LoanDirection.BORROWED && it.status != LoanStatus.SETTLED }
    }
    val lentBorrowersCount = remember(activeLentLoans) {
        activeLentLoans.map { it.contactKey }.distinct().size
    }
    val borrowedLendersCount = remember(activeBorrowedLoans) {
        activeBorrowedLoans.map { it.contactKey }.distinct().size
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            LendBookBottomBar(
                selectedTab = BottomNavTab.SUMMARY,
                onLentClick = onLentClick,
                onBorrowedClick = onBorrowedClick,
                onSummaryClick = {},
                onCalculatorClick = onCalculatorClick,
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
                    .testTag("summary_screen_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Summary",
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "Lent vs Borrowed • Profit Margin",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = onBackupClick,
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("summary_backup_button"),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = "Data and backup",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Surface(
                                onClick = onCurrencyClick,
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("summary_currency_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CurrencyExchange,
                                        contentDescription = "Change currency",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = uiState.currency.code,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                if (spread.hasBothSides) {
                    // Net Margin Hero Card
                    item(key = "net_margin_hero") {
                        NetMarginHeroCard(
                            spread = spread,
                            currency = uiState.currency,
                        )
                    }

                    // Visual Chart Card comparing Lent Out vs Borrowed & Interest Spread
                    item(key = "spread_chart") {
                        SpreadSummaryChartCard(
                            spread = spread,
                            currency = uiState.currency,
                        )
                    }

                    // 2x2 Side-by-Side Breakdown
                    item(key = "breakdown_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SummaryMetricTile(
                                    icon = Icons.AutoMirrored.Rounded.CallMade,
                                    iconTint = EmeraldHeroEnd,
                                    label = "Lent Principal",
                                    value = LoanCalculator.formatMoney(spread.lentPrincipal, uiState.currency),
                                    sublabel = "$lentBorrowersCount ${if (lentBorrowersCount == 1) "borrower" else "borrowers"} • ${activeLentLoans.size} active",
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryMetricTile(
                                    icon = Icons.AutoMirrored.Rounded.CallReceived,
                                    iconTint = StatusActiveFg,
                                    label = "Borrowed Principal",
                                    value = LoanCalculator.formatMoney(spread.borrowedPrincipal, uiState.currency),
                                    sublabel = "$borrowedLendersCount ${if (borrowedLendersCount == 1) "lender" else "lenders"} • ${activeBorrowedLoans.size} active",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SummaryMetricTile(
                                    icon = Icons.Rounded.Percent,
                                    iconTint = WarmGold,
                                    label = "Interest Earned",
                                    value = LoanCalculator.formatMoney(spread.lentInterest, uiState.currency),
                                    sublabel = "Avg ${formatRateOneDecimal(spread.avgLentRate)}% / yr",
                                    modifier = Modifier.weight(1f),
                                )
                                SummaryMetricTile(
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    iconTint = StatusDueSoonFg,
                                    label = "Interest Payable",
                                    value = LoanCalculator.formatMoney(spread.borrowedInterest, uiState.currency),
                                    sublabel = "Avg ${formatRateOneDecimal(spread.avgBorrowedRate)}% / yr",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else {
                    item(key = "incomplete_state") {
                        SummaryEmptyOrPartialCard(
                            hasLent = spread.lentPrincipal > 0.0,
                            hasBorrowed = spread.borrowedPrincipal > 0.0,
                            currency = uiState.currency,
                            lentPrincipal = spread.lentPrincipal,
                            borrowedPrincipal = spread.borrowedPrincipal,
                            onAddLentClick = onAddLentClick,
                            onAddBorrowedClick = onAddBorrowedClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetMarginHeroCard(
    spread: SpreadSummary,
    currency: CurrencyOption,
) {
    val isProfit = spread.netInterestSpread >= 0.0
    val sign = if (isProfit) "+" else ""
    val rateSign = if (spread.rateSpread >= 0.0) "+" else ""
    val profitMarginPercent = if (spread.lentInterest > 0.0) {
        (spread.netInterestSpread / spread.lentInterest) * 100.0
    } else {
        0.0
    }
    val gradient = if (isProfit) {
        Brush.linearGradient(colors = listOf(EmeraldHeroStart, EmeraldHeroEnd))
    } else {
        Brush.linearGradient(colors = listOf(Color(0xFF7F1D1D), Color(0xFFB91C1C)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(gradient)
            .padding(20.dp)
            .testTag("summary_net_margin_hero"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isProfit) "Net Profit Margin" else "Net Interest Shortfall",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isProfit) {
                                Icons.AutoMirrored.Rounded.TrendingUp
                            } else {
                                Icons.AutoMirrored.Rounded.TrendingDown
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "$rateSign${formatRateOneDecimal(spread.rateSpread)}% spread",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            Text(
                text = "$sign${LoanCalculator.formatMoney(spread.netInterestSpread, currency)}",
                style = MaterialTheme.typography.displayMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                ),
            )

            Text(
                text = if (spread.lentInterest > 0.0) {
                    "Earning ${formatRateOneDecimal(spread.avgLentRate)}% avg − Paying ${formatRateOneDecimal(spread.avgBorrowedRate)}% avg • ${formatRateOneDecimal(profitMarginPercent)}% margin on interest"
                } else {
                    "Comparing active lent and borrowed interest rates"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.82f),
                ),
            )
        }
    }
}

@Composable
private fun SummaryMetricTile(
    icon: ImageVector,
    iconTint: Color,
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
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SummaryEmptyOrPartialCard(
    hasLent: Boolean,
    hasBorrowed: Boolean,
    currency: CurrencyOption,
    lentPrincipal: Double,
    borrowedPrincipal: Double,
    onAddLentClick: () -> Unit,
    onAddBorrowedClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary_empty_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = when {
                    hasLent -> "Add a Borrowed Loan to Compare"
                    hasBorrowed -> "Add a Lent Loan to Compare"
                    else -> "No Active Loans Yet"
                },
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    hasLent -> "You have ${LoanCalculator.formatMoney(lentPrincipal, currency)} lent out. Add a loan you borrowed to see your profit margin and interest spread graph."
                    hasBorrowed -> "You have ${LoanCalculator.formatMoney(borrowedPrincipal, currency)} borrowed. Add a loan you lent out to see your profit margin and interest spread graph."
                    else -> "Add at least one loan on both the Lent and Borrowed tabs to view the visual comparison chart and net profit margin."
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!hasLent) {
                    Button(
                        onClick = onAddLentClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("summary_add_lent_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Borrower")
                    }
                }
                if (!hasBorrowed) {
                    if (!hasLent) {
                        OutlinedButton(
                            onClick = onAddBorrowedClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("summary_add_borrowed_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Lender")
                        }
                    } else {
                        Button(
                            onClick = onAddBorrowedClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("summary_add_borrowed_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Lender")
                        }
                    }
                }
            }
        }
    }
}

private fun formatRateOneDecimal(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}
