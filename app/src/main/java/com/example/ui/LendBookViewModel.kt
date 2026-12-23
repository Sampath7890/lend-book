package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BorrowerEntity
import com.example.data.CurrencyOption
import com.example.data.LendBookRepository
import com.example.data.PaymentEntity
import com.example.data.ReminderSettings
import com.example.domain.BorrowerLoanSummary
import com.example.domain.ContactGroupSummary
import com.example.domain.LoanCalculator
import com.example.domain.LoanFilter
import com.example.domain.PortfolioSummary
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
)

sealed interface AppScreen {
    data object Home : AppScreen
    data object Calculator : AppScreen
    data class Detail(
        val contactKey: String,
        val selectedLoanId: Long? = null,
    ) : AppScreen

    data class AddEdit(
        val editingBorrowerId: Long? = null,
        val prefillContact: PrefillContact? = null,
    ) : AppScreen
}

data class LendBookUiState(
    val isLoading: Boolean = true,
    val currency: CurrencyOption = CurrencyOption("INR", "₹", "Indian Rupee"),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val allLoans: List<BorrowerLoanSummary> = emptyList(),
    val allContacts: List<ContactGroupSummary> = emptyList(),
    val filteredGroupedContacts: Map<String, List<ContactGroupSummary>> = emptyMap(),
    val portfolio: PortfolioSummary = PortfolioSummary(),
    val searchQuery: String = "",
    val selectedFilter: LoanFilter = LoanFilter.ALL,
    val currentScreen: AppScreen = AppScreen.Home,
    val activeDetailContact: ContactGroupSummary? = null,
    val activeDetailLoan: BorrowerLoanSummary? = null,
    val editingBorrower: BorrowerEntity? = null,
    val prefillContact: PrefillContact? = null,
    val showCurrencyDialog: Boolean = false,
    val showReminderDialog: Boolean = false,
    val isReminderBannerDismissed: Boolean = false,
)

class LendBookViewModel(
    private val repository: LendBookRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(LoanFilter.ALL)
    private val currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    private val showCurrencyDialog = MutableStateFlow(false)
    private val showReminderDialog = MutableStateFlow(false)
    private val isReminderBannerDismissed = MutableStateFlow(false)

    private val rawBorrowers = repository.observeAllBorrowers()

    private data class DialogState(
        val showCurrency: Boolean,
        val showReminder: Boolean,
        val reminderSettings: ReminderSettings,
        val bannerDismissed: Boolean,
    )

    private val dialogState = combine(
        showCurrencyDialog,
        showReminderDialog,
        repository.reminderSettings,
        isReminderBannerDismissed,
    ) { currencyDlg, reminderDlg, reminderSettings, bannerDismissed ->
        DialogState(
            showCurrency = currencyDlg,
            showReminder = reminderDlg,
            reminderSettings = reminderSettings,
            bannerDismissed = bannerDismissed,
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
        val today = System.currentTimeMillis()
        val loanSummaries = records.map { LoanCalculator.summarizeBorrower(it, today) }
        val contactGroups = LoanCalculator.groupByContact(loanSummaries)
        val portfolio = LoanCalculator.summarizePortfolio(loanSummaries, contactGroups)

        val trimmedQuery = query.trim().lowercase()
        val filteredContacts = contactGroups.filter { contact ->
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
            contactGroups.firstOrNull { it.contactKey == detail.contactKey }
        }
        val activeDetailLoan = (screen as? AppScreen.Detail)?.let { detail ->
            activeDetailContact?.loans?.firstOrNull { it.id == detail.selectedLoanId }
                ?: activeDetailContact?.soonestDueLoan
        }
        val editingEntity = (screen as? AppScreen.AddEdit)?.editingBorrowerId?.let { editId ->
            records.firstOrNull { it.borrower.id == editId }?.borrower
        }
        val prefill = (screen as? AppScreen.AddEdit)?.prefillContact

        LendBookUiState(
            isLoading = false,
            currency = currency,
            reminderSettings = reminderSettings,
            allLoans = loanSummaries,
            allContacts = contactGroups,
            filteredGroupedContacts = grouped,
            portfolio = portfolio,
            searchQuery = query,
            selectedFilter = filter,
            currentScreen = screen,
            activeDetailContact = activeDetailContact,
            activeDetailLoan = activeDetailLoan,
            editingBorrower = editingEntity,
            prefillContact = prefill,
            showCurrencyDialog = currencyDlg,
            showReminderDialog = reminderDlg,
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

    fun openContactDetail(contactKey: String, loanId: Long? = null) {
        currentScreen.value = AppScreen.Detail(contactKey = contactKey, selectedLoanId = loanId)
    }

    fun selectDetailLoan(loanId: Long) {
        val current = currentScreen.value
        if (current is AppScreen.Detail) {
            currentScreen.value = current.copy(selectedLoanId = loanId)
        }
    }

    fun openAddBorrower() {
        currentScreen.value = AppScreen.AddEdit(editingBorrowerId = null, prefillContact = null)
    }

    fun openAddLoanForContact(contact: ContactGroupSummary) {
        currentScreen.value = AppScreen.AddEdit(
            editingBorrowerId = null,
            prefillContact = PrefillContact(
                contactKey = contact.contactKey,
                name = contact.name,
                phone = contact.phone,
            ),
        )
    }

    fun openEditLoan(loanId: Long) {
        currentScreen.value = AppScreen.AddEdit(editingBorrowerId = loanId, prefillContact = null)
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
            is AppScreen.Calculator -> AppScreen.Home
            is AppScreen.Detail -> AppScreen.Home
            is AppScreen.AddEdit -> {
                val editId = screen.editingBorrowerId
                val prefill = screen.prefillContact
                when {
                    prefill != null -> AppScreen.Detail(contactKey = prefill.contactKey)
                    editId != null -> {
                        val loan = uiState.value.allLoans.firstOrNull { it.id == editId }
                        if (loan != null) {
                            AppScreen.Detail(contactKey = loan.contactKey, selectedLoanId = loan.id)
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
                tenureMonths = tenureMonths.coerceAtLeast(1),
                startDateMillis = LoanCalculator.startOfDayMillis(startDateMillis),
                notes = notes.trim(),
                createdAtMillis = existingCreatedAt ?: System.currentTimeMillis(),
            )
            val savedId = repository.saveBorrower(entity)
            currentScreen.value = AppScreen.Detail(
                contactKey = resolvedContactKey,
                selectedLoanId = savedId,
            )
        }
    }

    fun deleteLoan(loan: BorrowerLoanSummary) {
        viewModelScope.launch {
            val siblingLoan = uiState.value.allLoans
                .firstOrNull { it.contactKey == loan.contactKey && it.id != loan.id }
            repository.deleteBorrower(loan.id)
            currentScreen.value = if (siblingLoan != null) {
                AppScreen.Detail(contactKey = siblingLoan.contactKey, selectedLoanId = siblingLoan.id)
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
