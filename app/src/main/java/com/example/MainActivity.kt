package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.LendBookDatabase
import com.example.data.LendBookRepository
import com.example.domain.LoanDirection
import com.example.notifications.DueReminderScheduler
import com.example.ui.AppScreen
import com.example.ui.LendBookViewModel
import com.example.ui.enableHighRefreshRate
import com.example.BuildConfig
import com.example.ui.components.CurrencyPickerDialog
import com.example.ui.components.DataBackupDialog
import com.example.ui.components.ReminderSettingsDialog
import com.example.ui.screens.AddEditBorrowerScreen
import com.example.ui.screens.BorrowerDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InterestCalculatorScreen
import com.example.ui.screens.SummaryScreen
import com.example.ui.theme.LendBookTheme

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = mutableStateOf<Pair<String, Long?>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()

        DueReminderScheduler.scheduleIfEnabled(applicationContext)
        extractDeepLink(intent)

        val database = LendBookDatabase.getInstance(applicationContext)
        val repository = LendBookRepository(database.lendBookDao(), applicationContext, database)

        setContent {
            val viewModel: LendBookViewModel = viewModel(
                factory = remember(repository) { LendBookViewModel.Factory(repository) }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val deepLink by pendingDeepLink

            LaunchedEffect(deepLink) {
                deepLink?.let { (contactKey, loanId) ->
                    viewModel.openContactDetail(contactKey, loanId)
                    pendingDeepLink.value = null
                }
            }

            LendBookTheme {
                Crossfade(
                    targetState = uiState.currentScreen,
                    animationSpec = tween(durationMillis = 220),
                    label = "screen_transition",
                ) { screen ->
                    when (screen) {
                        is AppScreen.Home -> {
                            HomeScreen(
                                uiState = uiState,
                                onSearchQueryChanged = viewModel::onSearchQueryChanged,
                                onFilterSelected = viewModel::onFilterSelected,
                                onContactClick = { contact -> viewModel.openContactDetail(contact.contactKey) },
                                onAddBorrowerClick = viewModel::openAddBorrower,
                                onCurrencyClick = { viewModel.setCurrencyDialogVisible(true) },
                                onRemindersClick = { viewModel.setReminderDialogVisible(true) },
                                onBackupClick = { viewModel.setBackupDialogVisible(true) },
                                onDismissReminderBanner = viewModel::dismissReminderBanner,
                                onLentTabClick = viewModel::openLentTab,
                                onBorrowedTabClick = viewModel::openBorrowedTab,
                                onSummaryClick = viewModel::openSummary,
                                onCalculatorClick = viewModel::openCalculator,
                            )
                        }

                        is AppScreen.Summary -> {
                            SummaryScreen(
                                uiState = uiState,
                                onLentClick = viewModel::openLentTab,
                                onBorrowedClick = viewModel::openBorrowedTab,
                                onCalculatorClick = viewModel::openCalculator,
                                onCurrencyClick = { viewModel.setCurrencyDialogVisible(true) },
                                onBackupClick = { viewModel.setBackupDialogVisible(true) },
                                onAddLentClick = { viewModel.openAddBorrower(LoanDirection.LENT) },
                                onAddBorrowedClick = { viewModel.openAddBorrower(LoanDirection.BORROWED) },
                            )
                        }

                        is AppScreen.Calculator -> {
                            InterestCalculatorScreen(
                                currency = uiState.currency,
                                onLentClick = viewModel::openLentTab,
                                onBorrowedClick = viewModel::openBorrowedTab,
                                onSummaryClick = viewModel::openSummary,
                                onCurrencyClick = { viewModel.setCurrencyDialogVisible(true) },
                            )
                        }

                        is AppScreen.Detail -> {
                            val contact = uiState.activeDetailContact
                            val selectedLoan = uiState.activeDetailLoan
                            if (contact != null && selectedLoan != null) {
                                BorrowerDetailScreen(
                                    contact = contact,
                                    selectedLoan = selectedLoan,
                                    currency = uiState.currency,
                                    onBack = viewModel::navigateBack,
                                    onSelectLoan = viewModel::selectDetailLoan,
                                    onAddAnotherLoan = { viewModel.openAddLoanForContact(contact) },
                                    onEditClick = { viewModel.openEditLoan(selectedLoan.id) },
                                    onDeleteLoan = { viewModel.deleteLoan(selectedLoan) },
                                    onRecordPayment = { amount, dateMillis, note ->
                                        viewModel.recordPayment(selectedLoan.id, amount, dateMillis, note)
                                    },
                                    onDeletePayment = viewModel::deletePayment,
                                )
                            } else {
                                HomeScreen(
                                    uiState = uiState,
                                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                                    onFilterSelected = viewModel::onFilterSelected,
                                    onContactClick = { item -> viewModel.openContactDetail(item.contactKey) },
                                    onAddBorrowerClick = viewModel::openAddBorrower,
                                    onCurrencyClick = { viewModel.setCurrencyDialogVisible(true) },
                                    onRemindersClick = { viewModel.setReminderDialogVisible(true) },
                                    onBackupClick = { viewModel.setBackupDialogVisible(true) },
                                    onDismissReminderBanner = viewModel::dismissReminderBanner,
                                    onLentTabClick = viewModel::openLentTab,
                                    onBorrowedTabClick = viewModel::openBorrowedTab,
                                    onSummaryClick = viewModel::openSummary,
                                    onCalculatorClick = viewModel::openCalculator,
                                )
                            }
                        }

                        is AppScreen.AddEdit -> {
                            AddEditBorrowerScreen(
                                existingBorrower = uiState.editingBorrower,
                                prefillContact = uiState.prefillContact,
                                existingContacts = uiState.allContacts,
                                initialDirection = uiState.addEditDirection,
                                currency = uiState.currency,
                                onBack = viewModel::navigateBack,
                                onSave = viewModel::saveBorrower,
                            )
                        }
                    }
                }

                if (uiState.showCurrencyDialog) {
                    CurrencyPickerDialog(
                        selectedCurrency = uiState.currency,
                        onSelect = viewModel::selectCurrency,
                        onDismiss = { viewModel.setCurrencyDialogVisible(false) },
                    )
                }

                if (uiState.showReminderDialog) {
                    ReminderSettingsDialog(
                        settings = uiState.reminderSettings,
                        allLoans = uiState.allLoans,
                        currency = uiState.currency,
                        onToggleEnabled = viewModel::setRemindersEnabled,
                        onSelectDaysBefore = viewModel::setReminderDaysBefore,
                        onDismiss = { viewModel.setReminderDialogVisible(false) },
                    )
                }

                if (uiState.showBackupDialog) {
                    DataBackupDialog(
                        lastBackupInfo = uiState.lastBackupInfo,
                        onBuildBackupJson = { viewModel.buildBackupJson(BuildConfig.VERSION_NAME) },
                        onRecordBackupCompleted = viewModel::recordBackupCompleted,
                        onMergeBackup = viewModel::mergeBackup,
                        onReplaceBackup = viewModel::replaceWithBackup,
                        onDismiss = { viewModel.setBackupDialogVisible(false) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val contactKey = intent?.getStringExtra(DueReminderScheduler.EXTRA_CONTACT_KEY)
        if (!contactKey.isNullOrBlank()) {
            val loanId = intent.getLongExtra(DueReminderScheduler.EXTRA_LOAN_ID, -1L)
                .takeIf { it > 0L }
            pendingDeepLink.value = contactKey to loanId
            intent.removeExtra(DueReminderScheduler.EXTRA_CONTACT_KEY)
            intent.removeExtra(DueReminderScheduler.EXTRA_LOAN_ID)
        }
    }
}
