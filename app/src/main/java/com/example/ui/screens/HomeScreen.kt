package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CurrencyOption
import com.example.domain.BorrowerLoanSummary
import com.example.domain.ContactGroupSummary
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.domain.LoanFilter
import com.example.domain.LoanStatus
import com.example.domain.PortfolioSummary
import com.example.ui.LendBookUiState
import com.example.ui.components.ContactAvatar
import com.example.ui.components.MessageLauncher
import com.example.ui.theme.EmeraldHeroEnd
import com.example.ui.theme.EmeraldHeroStart
import com.example.ui.theme.StatusDueSoonBg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledBg
import com.example.ui.theme.StatusSettledFg
import com.example.ui.theme.WarmGold

enum class BottomNavTab {
    LENT,
    BORROWED,
    SUMMARY,
    CALCULATOR,
}

@Composable
fun HomeScreen(
    uiState: LendBookUiState,
    onSearchQueryChanged: (String) -> Unit,
    onFilterSelected: (LoanFilter) -> Unit,
    onContactClick: (ContactGroupSummary) -> Unit,
    onAddBorrowerClick: () -> Unit,
    onCurrencyClick: () -> Unit,
    onRemindersClick: () -> Unit,
    onBackupClick: () -> Unit,
    onDismissReminderBanner: () -> Unit,
    onLentTabClick: () -> Unit,
    onBorrowedTabClick: () -> Unit,
    onSummaryClick: () -> Unit,
    onCalculatorClick: () -> Unit,
) {
    val context = LocalContext.current
    val direction = uiState.selectedDirection
    val isBorrowedTab = direction == LoanDirection.BORROWED
    val alertWindowDays = maxOf(uiState.reminderSettings.daysBeforeDue, 30)
    val allUrgentLoans = remember(uiState.allLoans, alertWindowDays) {
        uiState.allLoans
            .filter { it.status == LoanStatus.OVERDUE || (it.status != LoanStatus.SETTLED && it.daysLeft <= alertWindowDays) }
            .sortedBy { it.daysLeft }
    }
    val tabUrgentLoans = remember(allUrgentLoans, direction) {
        allUrgentLoans.filter { it.direction == direction }
    }
    val hasAnyOverdue = allUrgentLoans.any { it.status == LoanStatus.OVERDUE }
    val hasTabOverdue = tabUrgentLoans.any { it.status == LoanStatus.OVERDUE }
    val showBanner = tabUrgentLoans.isNotEmpty() && !uiState.isReminderBannerDismissed

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            LendBookBottomBar(
                selectedTab = if (isBorrowedTab) BottomNavTab.BORROWED else BottomNavTab.LENT,
                onLentClick = onLentTabClick,
                onBorrowedClick = onBorrowedTabClick,
                onSummaryClick = onSummaryClick,
                onCalculatorClick = onCalculatorClick,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddBorrowerClick,
                modifier = Modifier.testTag(if (isBorrowedTab) "add_lender_fab" else "add_borrower_fab"),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                icon = { Icon(imageVector = Icons.Rounded.Add, contentDescription = null) },
                text = {
                    Text(
                        text = if (isBorrowedTab) "Add Lender" else stringResource(R.string.action_add_borrower),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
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
                    .testTag("borrower_contacts_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 112.dp,
                ),
            ) {
                item(key = "header", contentType = "header") {
                    HomeHeader(
                        subtitle = if (isBorrowedTab) "Money You Borrowed • Payable" else "Money Lent Out • Receivable",
                        currency = uiState.currency,
                        remindersEnabled = uiState.reminderSettings.enabled,
                        hasUrgentAlerts = allUrgentLoans.isNotEmpty(),
                        hasOverdueAlerts = hasAnyOverdue,
                        onRemindersClick = onRemindersClick,
                        onBackupClick = onBackupClick,
                        onCurrencyClick = onCurrencyClick,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                item(key = "summary_card", contentType = "summary_card") {
                    TotalLentSummaryCard(
                        portfolio = uiState.portfolio,
                        currency = uiState.currency,
                        direction = direction,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                item(key = "reminder_banner", contentType = "reminder_banner") {
                    AnimatedVisibility(
                        visible = showBanner,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Column {
                            LoanReminderBanner(
                                urgentLoans = tabUrgentLoans,
                                currency = uiState.currency,
                                remindersEnabled = uiState.reminderSettings.enabled,
                                onReviewClick = {
                                    val targetFilter = if (hasTabOverdue) LoanFilter.OVERDUE else LoanFilter.DUE_SOON
                                    onFilterSelected(targetFilter)
                                },
                                onAlertsClick = onRemindersClick,
                                onDismissClick = onDismissReminderBanner,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                    if (!showBanner) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                if (uiState.allContacts.isNotEmpty()) {
                    item(key = "search_and_filters", contentType = "search_and_filters") {
                        ContactsSearchBar(
                            query = uiState.searchQuery,
                            onQueryChanged = onSearchQueryChanged,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FilterChipRow(
                            selectedFilter = uiState.selectedFilter,
                            portfolio = uiState.portfolio,
                            totalContactsCount = uiState.allContacts.size,
                            onFilterSelected = onFilterSelected,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                if (!uiState.isLoading && uiState.allContacts.isEmpty()) {
                    item(key = "empty_ledger", contentType = "empty_state") {
                        EmptyLedgerState(
                            direction = direction,
                            onAddBorrowerClick = onAddBorrowerClick,
                        )
                    }
                } else if (!uiState.isLoading && uiState.filteredGroupedContacts.isEmpty()) {
                    item(key = "empty_search", contentType = "empty_state") {
                        EmptySearchState(
                            direction = direction,
                            onClearFilters = {
                                onSearchQueryChanged("")
                                onFilterSelected(LoanFilter.ALL)
                            }
                        )
                    }
                } else {
                    uiState.filteredGroupedContacts.forEach { (letter, group) ->
                        item(key = "group_header_$letter", contentType = "group_header") {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.sp,
                                ),
                                modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 6.dp),
                            )
                        }

                        item(key = "group_card_$letter", contentType = "group_card") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 1.dp,
                            ) {
                                Column {
                                    group.forEachIndexed { index, contact ->
                                        BorrowerContactRow(
                                            contact = contact,
                                            currency = uiState.currency,
                                            onClick = { onContactClick(contact) },
                                            onMessageClick = {
                                                MessageLauncher.sendCustomContactMessage(
                                                    context = context,
                                                    contact = contact,
                                                    currency = uiState.currency,
                                                )
                                            },
                                        )
                                        if (index < group.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                                                thickness = 0.8.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    subtitle: String,
    currency: CurrencyOption,
    remindersEnabled: Boolean,
    hasUrgentAlerts: Boolean,
    hasOverdueAlerts: Boolean,
    onRemindersClick: () -> Unit,
    onBackupClick: () -> Unit,
    onCurrencyClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = onBackupClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_backup_button"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = stringResource(R.string.cd_data_backup),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Surface(
                onClick = onRemindersClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reminders_bell_button"),
                shape = RoundedCornerShape(14.dp),
                color = if (remindersEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (remindersEnabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsNone
                        },
                        contentDescription = "Due-date reminders",
                        tint = if (remindersEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    if (hasUrgentAlerts) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (hasOverdueAlerts) StatusOverdueFg else StatusDueSoonFg),
                        )
                    }
                }
            }

            Surface(
                onClick = onCurrencyClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("currency_selector_button"),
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
}

@Composable
private fun TotalLentSummaryCard(
    portfolio: PortfolioSummary,
    currency: CurrencyOption,
    direction: LoanDirection,
) {
    val isBorrowed = direction == LoanDirection.BORROWED
    val heroStart = if (isBorrowed) Color(0xFF1F2D3A) else EmeraldHeroStart
    val heroEnd = if (isBorrowed) Color(0xFF2E4959) else EmeraldHeroEnd
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("total_lent_summary_card"),
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 6.dp,
        color = heroStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(colors = listOf(heroStart, heroEnd))
                ),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.height * 0.85f,
                    center = Offset(size.width * 0.92f, size.height * 0.15f),
                )
                drawCircle(
                    color = WarmGold.copy(alpha = 0.18f),
                    radius = size.height * 0.55f,
                    center = Offset(size.width * 0.92f, size.height * 0.15f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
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
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = WarmGold,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Text(
                            text = if (isBorrowed) {
                                "Remaining to Pay Back (with Interest)"
                            } else {
                                stringResource(R.string.summary_total_lent_title)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White.copy(alpha = 0.86f),
                            ),
                        )
                    }

                    if (portfolio.overdueCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF991B1B),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFFDE68A),
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "${portfolio.overdueCount} Overdue",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = LoanCalculator.formatMoney(portfolio.totalRemainingWithInterest, currency),
                    style = MaterialTheme.typography.displayLarge.copy(
                        color = Color.White,
                        fontSize = 38.sp,
                        lineHeight = 42.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("total_lent_amount_text"),
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.8.dp, color = Color.White.copy(alpha = 0.16f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SummaryMetric(
                        label = if (isBorrowed) "Borrowed Money" else "Lent Out Money",
                        value = LoanCalculator.formatMoney(portfolio.totalLentOutPrincipal, currency),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryMetric(
                        label = if (isBorrowed) "Interest Payable" else "Interest Earning",
                        value = LoanCalculator.formatMoney(portfolio.totalInterestAmount, currency),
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
                    SummaryMetric(
                        label = if (isBorrowed) "Total Payable" else "Total Amount",
                        value = LoanCalculator.formatMoney(portfolio.totalAmountWithInterest, currency),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryMetric(
                        label = if (isBorrowed) "Repaid So Far" else "Collected Amount",
                        value = LoanCalculator.formatMoney(portfolio.totalCollected, currency),
                        valueColor = Color(0xFFA7F3D0),
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val personWord = if (isBorrowed) {
                        if (portfolio.activeBorrowersCount == 1) "lender" else "lenders"
                    } else {
                        if (portfolio.activeBorrowersCount == 1) "borrower" else "borrowers"
                    }
                    val loanWord = if (portfolio.activeLoansCount == 1) "loan" else "loans"
                    Text(
                        text = if (portfolio.activeLoansCount > portfolio.activeBorrowersCount) {
                            "${portfolio.activeBorrowersCount} $personWord • ${portfolio.activeLoansCount} active $loanWord"
                        } else {
                            "${portfolio.activeBorrowersCount} active $personWord"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.72f),
                        ),
                    )
                    Text(
                        text = "Due: ${LoanCalculator.formatMoney(portfolio.totalRemainingWithInterest, currency)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.9f),
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(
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

@Composable
private fun ContactsSearchBar(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_contacts_input"),
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier.testTag("clear_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    selectedFilter: LoanFilter,
    portfolio: PortfolioSummary,
    totalContactsCount: Int,
    onFilterSelected: (LoanFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LoanFilter.entries.forEach { filter ->
            val count = when (filter) {
                LoanFilter.ALL -> totalContactsCount
                LoanFilter.ACTIVE -> (portfolio.activeLoansCount - portfolio.dueSoonCount - portfolio.overdueCount).coerceAtLeast(0)
                LoanFilter.DUE_SOON -> portfolio.dueSoonCount
                LoanFilter.OVERDUE -> portfolio.overdueCount
                LoanFilter.SETTLED -> portfolio.settledCount
            }
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onFilterSelected(filter) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("filter_chip_${filter.name.lowercase()}"),
                label = {
                    Text(
                        text = if (count > 0) "${filter.label} ($count)" else filter.label,
                        style = MaterialTheme.typography.labelMedium,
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
}

@Composable
private fun BorrowerContactRow(
    contact: ContactGroupSummary,
    currency: CurrencyOption,
    onClick: () -> Unit,
    onMessageClick: () -> Unit,
) {
    val soonest = contact.soonestDueLoan
    val status = contact.overallStatus
    val countdownColor = when (status) {
        LoanStatus.OVERDUE -> StatusOverdueFg
        LoanStatus.DUE_SOON -> StatusDueSoonFg
        LoanStatus.SETTLED -> StatusSettledFg
        LoanStatus.ACTIVE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val subtitleText = if (contact.loanCount > 1) {
        when {
            status == LoanStatus.SETTLED -> "All ${contact.loanCount} loans settled"
            contact.overdueCount > 0 -> "${contact.overdueCount} overdue • ${LoanCalculator.formatDaysLeftShort(soonest)}"
            else -> "Soonest: ${LoanCalculator.formatDaysLeftShort(soonest)}"
        }
    } else {
        "${soonest.interestType.shortLabel} ${LoanCalculator.formatRate(soonest.annualInterestRate)} • ${LoanCalculator.formatDaysLeftShort(soonest)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("borrower_contact_row_${soonest.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(
            name = contact.name,
            size = 48.dp,
            fontSize = 20.sp,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (contact.loanCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "${contact.loanCount} loans",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (status == LoanStatus.SETTLED) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.Schedule
                    },
                    contentDescription = null,
                    tint = countdownColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(color = countdownColor),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (contact.totalPaid > 0 && status != LoanStatus.SETTLED) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { contact.averageRepaymentProgress },
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (status == LoanStatus.SETTLED) {
                    "Settled"
                } else {
                    LoanCalculator.formatMoney(contact.totalRemaining, currency)
                },
                style = MaterialTheme.typography.titleMedium.copy(
                    color = if (status == LoanStatus.SETTLED) {
                        StatusSettledFg
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (contact.direction == LoanDirection.BORROWED) {
                    "Borrowed ${LoanCalculator.formatMoney(contact.totalPrincipal, currency)}"
                } else {
                    "Lent ${LoanCalculator.formatMoney(contact.totalPrincipal, currency)}"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }

        IconButton(
            onClick = onMessageClick,
            modifier = Modifier.testTag("message_row_button_${soonest.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Message,
                contentDescription = "Send balance reminder to ${contact.name}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun LendBookBottomBar(
    selectedTab: BottomNavTab,
    onLentClick: () -> Unit,
    onBorrowedClick: () -> Unit,
    onSummaryClick: () -> Unit,
    onCalculatorClick: () -> Unit,
) {
    NavigationBar(
        modifier = Modifier.navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        NavigationBarItem(
            selected = selectedTab == BottomNavTab.LENT,
            onClick = onLentClick,
            icon = { Icon(imageVector = Icons.AutoMirrored.Rounded.CallMade, contentDescription = null) },
            label = { Text(text = "Lent", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag("nav_lent_tab"),
        )
        NavigationBarItem(
            selected = selectedTab == BottomNavTab.BORROWED,
            onClick = onBorrowedClick,
            icon = { Icon(imageVector = Icons.AutoMirrored.Rounded.CallReceived, contentDescription = null) },
            label = { Text(text = "Borrowed", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag("nav_borrowed_tab"),
        )
        NavigationBarItem(
            selected = selectedTab == BottomNavTab.SUMMARY,
            onClick = onSummaryClick,
            icon = { Icon(imageVector = Icons.Rounded.BarChart, contentDescription = null) },
            label = { Text(text = "Summary", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag("nav_summary_tab"),
        )
        NavigationBarItem(
            selected = selectedTab == BottomNavTab.CALCULATOR,
            onClick = onCalculatorClick,
            icon = { Icon(imageVector = Icons.Rounded.Calculate, contentDescription = null) },
            label = { Text(text = "Calculator", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag("nav_calculator_tab"),
        )
    }
}

@Composable
private fun EmptyLedgerState(
    direction: LoanDirection,
    onAddBorrowerClick: () -> Unit,
) {
    val isBorrowed = direction == LoanDirection.BORROWED
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_ledger_1797944384816),
            contentDescription = stringResource(R.string.cd_empty_illustration),
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = if (isBorrowed) "No lenders yet" else stringResource(R.string.empty_title),
            style = MaterialTheme.typography.headlineMedium.copy(
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isBorrowed) {
                "Add someone you borrowed money from to track the interest rate you pay, tenure, days left, and repayments."
            } else {
                stringResource(R.string.empty_description)
            },
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onAddBorrowerClick,
            modifier = Modifier
                .height(52.dp)
                .testTag(if (isBorrowed) "empty_add_lender_button" else "empty_add_borrower_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isBorrowed) "Add Lender" else stringResource(R.string.action_add_borrower),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun EmptySearchState(
    direction: LoanDirection,
    onClearFilters: () -> Unit,
) {
    val isBorrowed = direction == LoanDirection.BORROWED
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.empty_search_title),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onBackground,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_search_description),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onClearFilters,
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(if (isBorrowed) "Show All Lenders" else "Show All Borrowers")
        }
    }
}

@Composable
private fun LoanReminderBanner(
    urgentLoans: List<BorrowerLoanSummary>,
    currency: CurrencyOption,
    remindersEnabled: Boolean,
    onReviewClick: () -> Unit,
    onAlertsClick: () -> Unit,
    onDismissClick: () -> Unit,
) {
    val overdueCount = urgentLoans.count { it.status == LoanStatus.OVERDUE }
    val dueSoonCount = urgentLoans.size - overdueCount
    val hasOverdue = overdueCount > 0
    val totalDueAmount = urgentLoans.sumOf { it.remainingBalance }
    val mostUrgent = urgentLoans.firstOrNull() ?: return

    val containerBg = if (hasOverdue) StatusOverdueBg else StatusDueSoonBg
    val accentFg = if (hasOverdue) StatusOverdueFg else StatusDueSoonFg
    val titleText = when {
        overdueCount > 0 && dueSoonCount > 0 -> "$overdueCount overdue • $dueSoonCount due soon"
        overdueCount == 1 -> "1 loan is overdue"
        overdueCount > 1 -> "$overdueCount loans are overdue"
        dueSoonCount == 1 -> "1 loan approaching due date"
        else -> "$dueSoonCount loans approaching due date"
    }
    val subtitleText = "${mostUrgent.name} (${LoanCalculator.formatDaysLeftShort(mostUrgent)}) • ${
        LoanCalculator.formatMoney(totalDueAmount, currency)
    } due"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("loan_reminder_banner"),
        shape = RoundedCornerShape(20.dp),
        color = containerBg,
        onClick = onReviewClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentFg.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (hasOverdue) Icons.Rounded.WarningAmber else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = accentFg,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = accentFg.copy(alpha = 0.9f),
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier.testTag("dismiss_reminder_banner_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss reminder banner",
                        tint = accentFg.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onReviewClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("review_urgent_loans_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentFg,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = if (hasOverdue) "View Overdue" else "View Due Soon",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = onAlertsClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("banner_alerts_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = if (remindersEnabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsNone
                        },
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (remindersEnabled) "Alerts On" else "Set Alerts",
                        color = accentFg,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
