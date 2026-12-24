package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BorrowerEntity
import com.example.data.CurrencyOption
import com.example.data.LastBackupInfo
import com.example.data.LendBookRepository
import com.example.data.ParsedAndroidBackup
import com.example.data.PaymentEntity
import com.example.data.ReminderSettings
import com.example.data.RestoreSummary
import com.example.domain.BorrowerLoanSummary
import com.example.domain.ContactGroupSummary
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.domain.LoanFilter
import com.example.domain.PortfolioSummary
import com.example.domain.SpreadSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PrefillContact(
    val contactKey: String,
    val name: String,
    val phone: String,
    val direction: LoanDirection = LoanDirection.LENT,
)

sealed interface AppScreen {
    data object Home : AppScreen
    data object Summary : AppScreen
    data object Calculator : AppScreen
    data class Detail(
        val contactKey: String,
        val direction: LoanDirection = LoanDirection.LENT,
        val selectedLoanId: Long? = null,
    ) : AppScreen

    data class AddEdit(
        val editingBorrowerId: Long? = null,
        val direction: LoanDirection = LoanDirection.LENT,
        val prefillContact: PrefillContact? = null,
    ) : AppScreen
}

data class LendBookUiState(
    val isLoading: Boolean = true,
    val currency: CurrencyOption = CurrencyOption("INR", "₹", "Indian Rupee"),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val selectedDirection: LoanDirection = LoanDirection.LENT,
    val allLoans: List<BorrowerLoanSummary> = emptyList(),
    val allContacts: List<ContactGroupSummary> = emptyList(),
    val filteredGroupedContacts: Map<String, List<ContactGroupSummary>> = emptyMap(),
    val portfolio: PortfolioSummary = PortfolioSummary(),
    val spreadSummary: SpreadSummary = SpreadSummary(),
    val searchQuery: String = "",
    val selectedFilter: LoanFilter = LoanFilter.ALL,
    val currentScreen: AppScreen = AppScreen.Home,
    val activeDetailContact: ContactGroupSummary? = null,
    val activeDetailLoan: BorrowerLoanSummary? = null,
    val editingBorrower: BorrowerEntity? = null,
    val addEditDirection: LoanDirection = LoanDirection.LENT,
    val prefillContact: PrefillContact? = null,
    val showCurrencyDialog: Boolean = false,
    val showReminderDialog: Boolean = false,
    val showBackupDialog: Boolean = false,
    val lastBackupInfo: LastBackupInfo? = null,
    val isReminderBannerDismissed: Boolean = false,
)

class LendBookViewModel(
    private val repository: LendBookRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(LoanFilter.ALL)
    private val selectedDirection = MutableStateFlow(LoanDirection.LENT)
    private val currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    private val showCurrencyDialog = MutableStateFlow(false)
    private val showReminderDialog = MutableStateFlow(false)
    private val showBackupDialog = MutableStateFlow(false)
    private val isReminderBannerDismissed = MutableStateFlow(false)

    private val rawBorrowers = repository.observeAllBorrowers()

    init {
        viewModelScope.launch {
            repository.seedDemoDataIfEmpty()
        }
    }

    private data class DialogState(
        val showCurrency: Boolean,
        val showReminder: Boolean,
        val showBackup: Boolean,
        val lastBackupInfo: LastBackupInfo?,
        val reminderSettings: ReminderSettings,
        val bannerDismissed: Boolean,
        val direction: LoanDirection,
    )

    private val dialogState = combine(
        combine(showCurrencyDialog, showReminderDialog, showBackupDialog) { c, r, b -> Triple(c, r, b) },
        repository.lastBackupInfo,
        repository.reminderSettings,
        isReminderBannerDismissed,
        selectedDirection,
    ) { (currencyDlg, reminderDlg, backupDlg), lastBackup, reminderSettings, bannerDismissed, direction ->
        DialogState(
            showCurrency = currencyDlg,
            showReminder = reminderDlg,
            showBackup = backupDlg,
            lastBackupInfo = lastBackup,
            reminderSettings = reminderSettings,
            bannerDismissed = bannerDismissed,
            direction = direction,
        )
    }

    val uiState: StateFlow<LendBookUiState> = combine(
        rawBorrowers,
        repository.currency,
        searchQuery,
        selectedFilter,
        combine(currentScreen, dialogState) { screen, dialogs -> screen to dialogs },
    ) { records, currency, query, filter, (screen, dialogs) ->
        val currencyDlg = dialogs.showCurrency
        val reminderDlg = dialogs.showReminder
        val reminderSettings = dialogs.reminderSettings
        val bannerDismissed = dialogs.bannerDismissed
        val activeDirection = dialogs.direction
        val today = System.currentTimeMillis()

        val allLoanSummaries = records.map { LoanCalculator.summarizeBorrower(it, today) }
        val allContactGroups = LoanCalculator.groupByContact(allLoanSummaries)
        val spreadSummary = LoanCalculator.computeSpread(allLoanSummaries)

        val tabLoans = allLoanSummaries.filter { it.direction == activeDirection }
        val tabContacts = allContactGroups.filter { it.direction == activeDirection }
        val portfolio = LoanCalculator.summarizePortfolio(tabLoans, tabContacts)

        val trimmedQuery = query.trim().lowercase()
        val filteredContacts = tabContacts.filter { contact ->
            val matchesFilter = when (filter) {
                LoanFilter.ALL -> true
                LoanFilter.ACTIVE -> contact.loans.any { it.status.name == "ACTIVE" }
                LoanFilter.DUE_SOON -> contact.dueSoonCount > 0
                LoanFilter.OVERDUE -> contact.overdueCount > 0
                LoanFilter.SETTLED -> contact.activeLoanCount == 0
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                contact.name.lowercase().contains(trimmedQuery) ||
                contact.phone.lowercase().contains(trimmedQuery)
            matchesFilter && matchesQuery
        }

        val grouped = filteredContacts.groupBy { it.groupHeader }.toSortedMap()

        val activeDetailContact = (screen as? AppScreen.Detail)?.let { detail ->
            allContactGroups.firstOrNull {
                it.contactKey == detail.contactKey && it.direction == detail.direction
            } ?: allContactGroups.firstOrNull { it.contactKey == detail.contactKey }
        }
        val activeDetailLoan = (screen as? AppScreen.Detail)?.let { detail ->
            activeDetailContact?.loans?.firstOrNull { it.id == detail.selectedLoanId }
                ?: activeDetailContact?.soonestDueLoan
        }
        val addEditScreen = screen as? AppScreen.AddEdit
        val editingEntity = addEditScreen?.editingBorrowerId?.let { editId ->
            records.firstOrNull { it.borrower.id == editId }?.borrower
        }
        val prefill = addEditScreen?.prefillContact
        val addEditDirection = editingEntity?.let { LoanDirection.fromStorage(it.direction) }
            ?: prefill?.direction
            ?: addEditScreen?.direction
            ?: activeDirection

        LendBookUiState(
            isLoading = false,
            currency = currency,
            reminderSettings = reminderSettings,
            selectedDirection = activeDirection,
            allLoans = allLoanSummaries,
            allContacts = tabContacts,
            filteredGroupedContacts = grouped,
            portfolio = portfolio,
            spreadSummary = spreadSummary,
            searchQuery = query,
            selectedFilter = filter,
            currentScreen = screen,
            activeDetailContact = activeDetailContact,
            activeDetailLoan = activeDetailLoan,
            editingBorrower = editingEntity,
            addEditDirection = addEditDirection,
            prefillContact = prefill,
            showCurrencyDialog = currencyDlg,
            showReminderDialog = reminderDlg,
            showBackupDialog = dialogs.showBackup,
            lastBackupInfo = dialogs.lastBackupInfo,
            isReminderBannerDismissed = bannerDismissed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LendBookUiState(),
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: LoanFilter) {
        selectedFilter.value = filter
    }

    fun openLentTab() {
        selectedDirection.value = LoanDirection.LENT
        searchQuery.value = ""
        selectedFilter.value = LoanFilter.ALL
        currentScreen.value = AppScreen.Home
    }

    fun openBorrowedTab() {
        selectedDirection.value = LoanDirection.BORROWED
        searchQuery.value = ""
        selectedFilter.value = LoanFilter.ALL
        currentScreen.value = AppScreen.Home
    }

    fun openContactDetail(
        contactKey: String,
        loanId: Long? = null,
        direction: LoanDirection? = null,
    ) {
        val resolvedDirection = direction
            ?: loanId?.let { id -> uiState.value.allLoans.firstOrNull { it.id == id }?.direction }
            ?: selectedDirection.value
        selectedDirection.value = resolvedDirection
        currentScreen.value = AppScreen.Detail(
            contactKey = contactKey,
            direction = resolvedDirection,
            selectedLoanId = loanId,
        )
    }

    fun selectDetailLoan(loanId: Long) {
        val current = currentScreen.value
        if (current is AppScreen.Detail) {
            currentScreen.value = current.copy(selectedLoanId = loanId)
        }
    }

    fun openAddBorrower(direction: LoanDirection = selectedDirection.value) {
        currentScreen.value = AppScreen.AddEdit(
            editingBorrowerId = null,
            direction = direction,
            prefillContact = null,
        )
    }

    fun openAddLoanForContact(contact: ContactGroupSummary) {
        currentScreen.value = AppScreen.AddEdit(
            editingBorrowerId = null,
            direction = contact.direction,
            prefillContact = PrefillContact(
                contactKey = contact.contactKey,
                name = contact.name,
                phone = contact.phone,
                direction = contact.direction,
            ),
        )
    }

    fun openEditLoan(loanId: Long) {
        val loanDir = uiState.value.allLoans.firstOrNull { it.id == loanId }?.direction
            ?: selectedDirection.value
        currentScreen.value = AppScreen.AddEdit(
            editingBorrowerId = loanId,
            direction = loanDir,
            prefillContact = null,
        )
    }

    fun openSummary() {
        currentScreen.value = AppScreen.Summary
    }

    fun openCalculator() {
        currentScreen.value = AppScreen.Calculator
    }

    fun openHome() {
        currentScreen.value = AppScreen.Home
    }

    fun navigateBack() {
        currentScreen.value = when (val screen = currentScreen.value) {
            is AppScreen.Home -> AppScreen.Home
            is AppScreen.Summary -> AppScreen.Home
            is AppScreen.Calculator -> AppScreen.Home
            is AppScreen.Detail -> AppScreen.Home
            is AppScreen.AddEdit -> {
                val editId = screen.editingBorrowerId
                val prefill = screen.prefillContact
                when {
                    prefill != null -> AppScreen.Detail(
                        contactKey = prefill.contactKey,
                        direction = prefill.direction,
                    )
                    editId != null -> {
                        val loan = uiState.value.allLoans.firstOrNull { it.id == editId }
                        if (loan != null) {
                            AppScreen.Detail(
                                contactKey = loan.contactKey,
                                direction = loan.direction,
                                selectedLoanId = loan.id,
                            )
                        } else {
                            AppScreen.Home
                        }
                    }
                    else -> AppScreen.Home
                }
            }
        }
    }

    fun setCurrencyDialogVisible(visible: Boolean) {
        showCurrencyDialog.value = visible
    }

    fun setReminderDialogVisible(visible: Boolean) {
        showReminderDialog.value = visible
    }

    fun setBackupDialogVisible(visible: Boolean) {
        showBackupDialog.value = visible
    }

    suspend fun buildBackupJson(appVersion: String): Pair<String, LastBackupInfo> {
        return repository.buildBackupJson(appVersion)
    }

    fun recordBackupCompleted(info: LastBackupInfo) {
        repository.recordBackupCompleted(info)
    }

    suspend fun mergeBackup(parsed: ParsedAndroidBackup): RestoreSummary {
        return repository.mergeBackup(parsed)
    }

    suspend fun replaceWithBackup(parsed: ParsedAndroidBackup): RestoreSummary {
        return repository.replaceWithBackup(parsed)
    }

    fun dismissReminderBanner() {
        isReminderBannerDismissed.value = true
    }

    fun selectCurrency(option: CurrencyOption) {
        repository.setCurrency(option)
        showCurrencyDialog.value = false
    }

    fun setRemindersEnabled(enabled: Boolean) {
        repository.setRemindersEnabled(enabled)
    }

    fun setReminderDaysBefore(days: Int) {
        repository.setReminderDaysBefore(days)
    }

    fun saveBorrower(
        existingId: Long?,
        existingContactKey: String?,
        direction: LoanDirection,
        name: String,
        phone: String,
        principalAmount: Double,
        annualInterestRate: Double,
        interestType: String,
        interestMode: String,
        tenureMonths: Int,
        startDateMillis: Long,
        notes: String,
        existingCreatedAt: Long?,
    ) {
        viewModelScope.launch {
            val trimmedName = name.trim()
            val trimmedPhone = phone.trim()
            val resolvedContactKey = existingContactKey?.takeIf { it.isNotBlank() }
                ?: LoanCalculator.computeContactKey(trimmedName, trimmedPhone)

            val entity = BorrowerEntity(
                id = existingId ?: 0L,
                name = trimmedName,
                phone = trimmedPhone,
                principalAmount = principalAmount,
                annualInterestRate = annualInterestRate.coerceAtLeast(0.0),
                interestType = interestType,
                interestMode = interestMode,
                contactKey = resolvedContactKey,
                direction = direction.name,
                tenureMonths = tenureMonths.coerceAtLeast(1),
                startDateMillis = LoanCalculator.startOfDayMillis(startDateMillis),
                notes = notes.trim(),
                createdAtMillis = existingCreatedAt ?: System.currentTimeMillis(),
            )
            val savedId = repository.saveBorrower(entity)
            selectedDirection.value = direction
            currentScreen.value = AppScreen.Detail(
                contactKey = resolvedContactKey,
                direction = direction,
                selectedLoanId = savedId,
            )
        }
    }

    fun deleteLoan(loan: BorrowerLoanSummary) {
        viewModelScope.launch {
            val siblingLoan = uiState.value.allLoans.firstOrNull {
                it.direction == loan.direction && it.contactKey == loan.contactKey && it.id != loan.id
            }
            repository.deleteBorrower(loan.id)
            currentScreen.value = if (siblingLoan != null) {
                AppScreen.Detail(
                    contactKey = siblingLoan.contactKey,
                    direction = siblingLoan.direction,
                    selectedLoanId = siblingLoan.id,
                )
            } else {
                AppScreen.Home
            }
        }
    }

    fun recordPayment(
        borrowerId: Long,
        amount: Double,
        paymentDateMillis: Long,
        note: String,
    ) {
        viewModelScope.launch {
            repository.recordPayment(
                PaymentEntity(
                    borrowerId = borrowerId,
                    amount = amount,
                    paymentDateMillis = LoanCalculator.startOfDayMillis(paymentDateMillis),
                    note = note.trim(),
                )
            )
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.deletePayment(payment)
        }
    }

    class Factory(private val repository: LendBookRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LendBookViewModel(repository) as T
        }
    }
}
