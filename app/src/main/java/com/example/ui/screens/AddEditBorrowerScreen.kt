package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BorrowerEntity
import com.example.data.CurrencyOption
import com.example.domain.ContactGroupSummary
import com.example.domain.InterestMode
import com.example.domain.InterestType
import com.example.domain.LoanCalculator
import com.example.domain.LoanDirection
import com.example.ui.PrefillContact
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditBorrowerScreen(
    existingBorrower: BorrowerEntity?,
    prefillContact: PrefillContact?,
    existingContacts: List<ContactGroupSummary>,
    initialDirection: LoanDirection,
    currency: CurrencyOption,
    onBack: () -> Unit,
    onSave: (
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
    ) -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedDirection by remember(existingBorrower, prefillContact, initialDirection) {
        mutableStateOf(
            existingBorrower?.let { LoanDirection.fromStorage(it.direction) }
                ?: prefillContact?.direction
                ?: initialDirection
        )
    }
    val isBorrowed = selectedDirection == LoanDirection.BORROWED

    var name by remember(existingBorrower, prefillContact) {
        mutableStateOf(existingBorrower?.name ?: prefillContact?.name ?: "")
    }
    var phone by remember(existingBorrower, prefillContact) {
        mutableStateOf(existingBorrower?.phone ?: prefillContact?.phone ?: "")
    }
    var linkedContactKey by remember(existingBorrower, prefillContact) {
        mutableStateOf(existingBorrower?.contactKey ?: prefillContact?.contactKey)
    }
    var principalText by remember(existingBorrower) {
        mutableStateOf(existingBorrower?.principalAmount?.let { cleanNumber(it) } ?: "")
    }
    var rateText by remember(existingBorrower) {
        mutableStateOf(existingBorrower?.annualInterestRate?.let { cleanNumber(it) } ?: "12")
    }
    var selectedInterestType by remember(existingBorrower) {
        mutableStateOf(InterestType.fromStorage(existingBorrower?.interestType))
    }
    var selectedInterestMode by remember(existingBorrower) {
        mutableStateOf(InterestMode.fromStorage(existingBorrower?.interestMode))
    }
    var tenureMonthsText by remember(existingBorrower) {
        mutableStateOf((existingBorrower?.tenureMonths ?: 12).toString())
    }
    var startDateMillis by remember(existingBorrower) {
        mutableStateOf(
            existingBorrower?.startDateMillis ?: LoanCalculator.startOfDayMillis(System.currentTimeMillis())
        )
    }
    var notes by remember(existingBorrower) { mutableStateOf(existingBorrower?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var principalError by remember { mutableStateOf<String?>(null) }
    var tenureError by remember { mutableStateOf<String?>(null) }

    val matchingExistingContact = remember(name, linkedContactKey, existingBorrower, existingContacts, selectedDirection) {
        if (existingBorrower != null || linkedContactKey != null || name.trim().length < 2) {
            null
        } else {
            existingContacts.firstOrNull {
                it.direction == selectedDirection &&
                    it.name.trim().equals(name.trim(), ignoreCase = true)
            }
        }
    }

    val parsedPrincipal = principalText.toDoubleOrNull() ?: 0.0
    val parsedRate = rateText.toDoubleOrNull() ?: 0.0
    val parsedTenure = tenureMonthsText.toIntOrNull() ?: 0
    val previewInterest = LoanCalculator.computeInterest(
        principal = parsedPrincipal,
        annualInterestRatePercent = parsedRate,
        tenureMonths = parsedTenure,
        interestType = selectedInterestType,
    )
    val previewTotal = parsedPrincipal + previewInterest
    val previewDueDate = if (parsedTenure > 0) {
        LoanCalculator.computeDueDateMillis(startDateMillis, parsedTenure)
    } else {
        startDateMillis
    }
    val previewDays = if (parsedTenure > 0) {
        LoanCalculator.daysBetween(startDateMillis, previewDueDate)
    } else {
        0
    }

    val isAddingAdditionalLoan = existingBorrower == null && prefillContact != null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            existingBorrower != null -> "Edit Loan"
                            isAddingAdditionalLoan -> "Add New Loan"
                            isBorrowed -> "Add Lender"
                            else -> "Add Borrower"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("form_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Contact Information Card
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
                            text = if (isAddingAdditionalLoan) {
                                "Additional Loan For"
                            } else {
                                "Contact Info"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )

                        if (!isAddingAdditionalLoan) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Record Type",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    listOf(
                                        LoanDirection.LENT to "Lent Out",
                                        LoanDirection.BORROWED to "Borrowed",
                                    ).forEach { (dir, label) ->
                                        val isSelected = selectedDirection == dir
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                if (selectedDirection != dir) {
                                                    selectedDirection = dir
                                                    if (existingBorrower == null) {
                                                        linkedContactKey = null
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("direction_${dir.name.lowercase()}"),
                                            label = {
                                                Text(
                                                    text = label,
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
                            }
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                nameError = null
                                if (existingBorrower == null && prefillContact == null) {
                                    linkedContactKey = null
                                }
                            },
                            enabled = !isAddingAdditionalLoan,
                            label = { Text(if (isBorrowed) "Lender Name *" else "Borrower Name *") },
                            placeholder = { Text(if (isBorrowed) "e.g., Suresh Rao" else "e.g., Ramesh Kumar") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            isError = nameError != null,
                            supportingText = nameError?.let { { Text(it) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("borrower_name_input"),
                        )

                        if (matchingExistingContact != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        name = matchingExistingContact.name
                                        phone = matchingExistingContact.phone
                                        linkedContactKey = matchingExistingContact.contactKey
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Existing contact found (${matchingExistingContact.loanCount} loan(s)). Tap to add under ${matchingExistingContact.name}.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            enabled = !isAddingAdditionalLoan,
                            label = { Text("Phone Number (optional)") },
                            placeholder = { Text("For quick calling") },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("borrower_phone_input"),
                        )
                    }
                }

                // Loan Terms Card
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
                            text = "Loan Terms",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )

                        OutlinedTextField(
                            value = principalText,
                            onValueChange = {
                                principalText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                principalError = null
                            },
                            label = {
                                Text(
                                    if (isBorrowed) {
                                        "Amount Borrowed (${currency.symbol.trim()}) *"
                                    } else {
                                        "Amount Lent (${currency.symbol.trim()}) *"
                                    }
                                )
                            },
                            placeholder = { Text("e.g., 50000") },
                            isError = principalError != null,
                            supportingText = principalError?.let { { Text(it) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("borrower_amount_input"),
                        )

                        // Interest Type Selector (Simple Flat vs Compound)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Interest Type",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                InterestType.entries.forEach { type ->
                                    val selected = selectedInterestType == type
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedInterestType = type },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("interest_type_${type.name.lowercase()}"),
                                        label = {
                                            Text(text = type.label, style = MaterialTheme.typography.labelLarge)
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

                        // Interest Mode Selector (Fixed Tenure vs Reducing Balance)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isBorrowed) "When You Pay Early" else "When Borrower Pays Early",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                InterestMode.entries.forEach { mode ->
                                    val selected = selectedInterestMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedInterestMode = mode },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("interest_mode_${mode.name.lowercase()}"),
                                        label = {
                                            Text(text = mode.label, style = MaterialTheme.typography.labelMedium)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                            Text(
                                text = selectedInterestMode.description,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = rateText,
                                onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Interest % / yr") },
                                placeholder = { Text("12") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("borrower_rate_input"),
                            )

                            OutlinedTextField(
                                value = tenureMonthsText,
                                onValueChange = {
                                    tenureMonthsText = it.filter { ch -> ch.isDigit() }
                                    tenureError = null
                                },
                                label = { Text("Tenure (Months)") },
                                isError = tenureError != null,
                                supportingText = tenureError?.let { { Text(it) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("borrower_tenure_input"),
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
                                    selected = parsedTenure == months,
                                    onClick = {
                                        tenureMonthsText = months.toString()
                                        tenureError = null
                                    },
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

                        Surface(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("start_date_picker_button"),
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
                                        text = if (isBorrowed) "Start Date (Money Borrowed)" else "Start Date (Money Given)",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                                Text(
                                    text = LoanCalculator.formatDate(startDateMillis),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes (optional)") },
                            placeholder = { Text("Purpose or agreement details") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("borrower_notes_input"),
                        )
                    }
                }

                // Live Loan Preview Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Loan Summary Preview",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        PreviewRow(
                            label = "Fixed Due Date",
                            value = if (parsedTenure > 0) {
                                "${LoanCalculator.formatDate(previewDueDate)} ($previewDays days)"
                            } else {
                                "—"
                            },
                        )
                        PreviewRow(
                            label = "${selectedInterestType.label} • ${selectedInterestMode.shortLabel} (${LoanCalculator.formatRate(parsedRate)})",
                            value = LoanCalculator.formatMoney(previewInterest, currency),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Payable",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = LoanCalculator.formatMoney(previewTotal, currency),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (selectedInterestMode == InterestMode.REDUCING) {
                                    "Interest drops automatically on the days after each partial payment."
                                } else if (isBorrowed) {
                                    "You can pay any amount anytime; interest stays fixed for the tenure."
                                } else {
                                    "Borrower can pay any amount anytime; interest stays fixed for the tenure."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val amount = principalText.toDoubleOrNull()
                        val rate = rateText.toDoubleOrNull() ?: 0.0
                        val tenure = tenureMonthsText.toIntOrNull()

                        var valid = true
                        if (trimmedName.isEmpty()) {
                            nameError = if (isBorrowed) {
                                "Please enter the lender's name"
                            } else {
                                "Please enter the borrower's name"
                            }
                            valid = false
                        }
                        if (amount == null || amount <= 0.0) {
                            principalError = "Enter an amount greater than 0"
                            valid = false
                        }
                        if (tenure == null || tenure <= 0) {
                            tenureError = "Enter at least 1 month"
                            valid = false
                        }
                        if (valid && amount != null && tenure != null) {
                            onSave(
                                existingBorrower?.id,
                                linkedContactKey,
                                selectedDirection,
                                trimmedName,
                                phone,
                                amount,
                                rate.coerceAtLeast(0.0),
                                selectedInterestType.name,
                                selectedInterestMode.name,
                                tenure,
                                startDateMillis,
                                notes,
                                existingBorrower?.createdAtMillis,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("save_borrower_button"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = when {
                            existingBorrower != null -> "Update Loan"
                            isAddingAdditionalLoan -> "Save New Loan"
                            isBorrowed -> "Save Lender"
                            else -> stringResource(R.string.action_save_borrower)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            startDateMillis = LoanCalculator.startOfDayMillis(it)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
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

@Composable
private fun PreviewRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            ),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

private fun cleanNumber(value: Double): String {
    return if (abs(value - value.roundToLong()) < 0.005) {
        value.roundToLong().toString()
    } else {
        value.toString()
    }
}
