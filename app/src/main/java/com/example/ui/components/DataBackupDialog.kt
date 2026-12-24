package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BackupParseResult
import com.example.data.BackupPreview
import com.example.data.LastBackupInfo
import com.example.data.LendBookBackupManager
import com.example.data.ParsedAndroidBackup
import com.example.data.RestoreMode
import com.example.data.RestoreSummary
import com.example.notifications.DueReminderScheduler
import com.example.ui.theme.StatusDueSoonBg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledBg
import com.example.ui.theme.StatusSettledFg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private data class PendingExportPayload(
    val json: String,
    val info: LastBackupInfo,
)

private enum class BannerTone {
    SUCCESS,
    INFO,
    ERROR,
}

private data class BackupStatusMessage(
    val tone: BannerTone,
    val text: String,
)

@Composable
fun DataBackupDialog(
    lastBackupInfo: LastBackupInfo?,
    onBuildBackupJson: suspend () -> Pair<String, LastBackupInfo>,
    onRecordBackupCompleted: (LastBackupInfo) -> Unit,
    onMergeBackup: suspend (ParsedAndroidBackup) -> RestoreSummary,
    onReplaceBackup: suspend (ParsedAndroidBackup) -> RestoreSummary,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExport by remember { mutableStateOf<PendingExportPayload?>(null) }
    var pendingSafetyExport by remember { mutableStateOf<PendingExportPayload?>(null) }
    var pendingReplacePreview by remember { mutableStateOf<BackupPreview?>(null) }

    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var selectedMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var showReplaceConfirmDialog by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<BackupStatusMessage?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val payload = pendingExport
        pendingExport = null
        if (uri == null || payload == null) {
            isBusy = false
            statusMessage = BackupStatusMessage(
                tone = BannerTone.INFO,
                text = "Backup export was cancelled.",
            )
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val writeResult = withContext(Dispatchers.IO) {
                LendBookBackupManager.writeTextToUri(context, uri, payload.json)
            }
            isBusy = false
            writeResult.fold(
                onSuccess = {
                    onRecordBackupCompleted(payload.info)
                    statusMessage = BackupStatusMessage(
                        tone = BannerTone.SUCCESS,
                        text = "Backup saved (${payload.info.loanCount} loans, ${payload.info.paymentCount} payments).",
                    )
                },
                onFailure = { err ->
                    statusMessage = BackupStatusMessage(
                        tone = BannerTone.ERROR,
                        text = err.message ?: "Could not write backup file.",
                    )
                },
            )
        }
    }

    val safetyBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val safetyPayload = pendingSafetyExport
        val targetPreview = pendingReplacePreview
        pendingSafetyExport = null
        pendingReplacePreview = null

        if (uri == null || safetyPayload == null || targetPreview == null) {
            isBusy = false
            statusMessage = BackupStatusMessage(
                tone = BannerTone.INFO,
                text = "Replace cancelled. Safety backup was not saved, so your existing data was not modified.",
            )
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val writeResult = withContext(Dispatchers.IO) {
                LendBookBackupManager.writeTextToUri(context, uri, safetyPayload.json)
            }
            if (writeResult.isFailure) {
                isBusy = false
                statusMessage = BackupStatusMessage(
                    tone = BannerTone.ERROR,
                    text = "Safety backup failed (${writeResult.exceptionOrNull()?.message ?: "write error"}). Existing data was kept untouched.",
                )
                return@launch
            }

            onRecordBackupCompleted(safetyPayload.info)
            val replaceResult = runCatching {
                onReplaceBackup(targetPreview.parsed)
            }
            isBusy = false
            replaceResult.fold(
                onSuccess = { summary ->
                    if (targetPreview.parsed.preferences.remindersEnabled) {
                        DueReminderScheduler.scheduleDailyReminder(context)
                    } else {
                        DueReminderScheduler.cancelDailyReminder(context)
                    }
                    preview = null
                    selectedMode = RestoreMode.MERGE
                    statusMessage = BackupStatusMessage(
                        tone = BannerTone.SUCCESS,
                        text = "Safety backup saved and data replaced (${summary.totalRestoredLoans} loans, ${summary.totalRestoredPayments} payments restored).",
                    )
                },
                onFailure = { err ->
                    statusMessage = BackupStatusMessage(
                        tone = BannerTone.ERROR,
                        text = "Replace failed safely: ${err.message ?: "database error"}. Existing records were rolled back.",
                    )
                },
            )
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            isBusy = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val textResult = withContext(Dispatchers.IO) {
                LendBookBackupManager.readTextFromUri(context, uri)
            }
            isBusy = false
            textResult.fold(
                onSuccess = { raw ->
                    when (val parsed = LendBookBackupManager.parseAndValidateBackup(raw)) {
                        is BackupParseResult.Success -> {
                            preview = parsed.preview
                            selectedMode = RestoreMode.MERGE
                            statusMessage = null
                        }
                        is BackupParseResult.Error -> {
                            preview = null
                            statusMessage = BackupStatusMessage(
                                tone = BannerTone.ERROR,
                                text = parsed.message,
                            )
                        }
                    }
                },
                onFailure = { err ->
                    preview = null
                    statusMessage = BackupStatusMessage(
                        tone = BannerTone.ERROR,
                        text = err.message ?: "Could not read the selected file.",
                    )
                },
            )
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("data_backup_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.backup_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                statusMessage?.let { msg ->
                    val (bg, fg, icon) = when (msg.tone) {
                        BannerTone.SUCCESS -> Triple(StatusSettledBg, StatusSettledFg, Icons.Rounded.CheckCircle)
                        BannerTone.INFO -> Triple(StatusDueSoonBg, StatusDueSoonFg, Icons.Rounded.Info)
                        BannerTone.ERROR -> Triple(StatusOverdueBg, StatusOverdueFg, Icons.Rounded.ErrorOutline)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_status_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = fg,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }

                // Backup Section
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Backup",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        Text(
                            text = stringResource(R.string.backup_included_info),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Text(
                            text = if (lastBackupInfo != null) {
                                "Last backup: ${formatDisplayTimestamp(lastBackupInfo.exportedAtIso)} (${lastBackupInfo.loanCount} loans, ${lastBackupInfo.paymentCount} payments)"
                            } else {
                                "Last backup: No backup saved yet"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.testTag("last_backup_info_text"),
                        )
                        Button(
                            onClick = {
                                if (isBusy) return@Button
                                isBusy = true
                                scope.launch {
                                    val result = runCatching { onBuildBackupJson() }
                                    result.fold(
                                        onSuccess = { (json, info) ->
                                            pendingExport = PendingExportPayload(json, info)
                                            createBackupLauncher.launch(LendBookBackupManager.suggestedBackupFileName())
                                        },
                                        onFailure = { err ->
                                            isBusy = false
                                            statusMessage = BackupStatusMessage(
                                                tone = BannerTone.ERROR,
                                                text = err.message ?: "Could not prepare backup data.",
                                            )
                                        },
                                    )
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_backup_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_action_create))
                        }
                        Text(
                            text = stringResource(R.string.backup_security_notice),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                HorizontalDivider()

                // Restore Section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Restore",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                    FilledTonalButton(
                        onClick = {
                            if (isBusy) return@FilledTonalButton
                            isBusy = true
                            openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("select_backup_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.restore_action_select))
                    }

                    preview?.let { p ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_preview_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Preview Backup",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                                Text(
                                    text = "Exported: ${formatDisplayTimestamp(p.exportedAt)} • v${p.appVersion}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                                Text(
                                    text = if (p.isEmptyBackup) {
                                        "Empty backup (0 loans, 0 payments)"
                                    } else {
                                        "${p.totalLoans} loans (${p.lentLoans} Lent, ${p.borrowedLoans} Borrowed) • ${p.totalPayments} payments • ${p.currencyCode}"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                                if (p.isEmptyBackup) {
                                    Text(
                                        text = "Restoring an empty backup will not auto-add demo loans.",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = StatusDueSoonFg,
                                        ),
                                    )
                                }

                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Restore Mode",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RestoreModeOptionCard(
                                        title = "Merge",
                                        subtitle = "Keep existing + add missing",
                                        selected = selectedMode == RestoreMode.MERGE,
                                        onClick = { selectedMode = RestoreMode.MERGE },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("restore_mode_merge"),
                                    )
                                    RestoreModeOptionCard(
                                        title = "Replace",
                                        subtitle = "Save backup first, then overwrite",
                                        selected = selectedMode == RestoreMode.REPLACE,
                                        onClick = { selectedMode = RestoreMode.REPLACE },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("restore_mode_replace"),
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                if (selectedMode == RestoreMode.MERGE) {
                                    Button(
                                        onClick = {
                                            if (isBusy) return@Button
                                            isBusy = true
                                            scope.launch {
                                                val res = runCatching { onMergeBackup(p.parsed) }
                                                isBusy = false
                                                res.fold(
                                                    onSuccess = { summary ->
                                                        preview = null
                                                        val details = buildString {
                                                            append("Merge complete: ${summary.addedLoans} loan(s) added, ${summary.addedPayments} payment(s) added")
                                                            if (summary.skippedDuplicatePayments > 0) {
                                                                append(", ${summary.skippedDuplicatePayments} duplicate(s) skipped")
                                                            }
                                                            if (summary.skippedConflictingLoans > 0 || summary.skippedConflictingPayments > 0) {
                                                                append(", ${summary.skippedConflictingLoans + summary.skippedConflictingPayments} conflict(s) preserved")
                                                            }
                                                            append(".")
                                                        }
                                                        statusMessage = BackupStatusMessage(
                                                            tone = BannerTone.SUCCESS,
                                                            text = details,
                                                        )
                                                    },
                                                    onFailure = { err ->
                                                        statusMessage = BackupStatusMessage(
                                                            tone = BannerTone.ERROR,
                                                            text = "Merge failed cleanly: ${err.message ?: "database error"}.",
                                                        )
                                                    },
                                                )
                                            }
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("apply_merge_button"),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text(stringResource(R.string.restore_action_merge))
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { showReplaceConfirmDialog = true },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error,
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("apply_replace_button"),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.restore_action_replace))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (!isBusy) onDismiss() },
                enabled = !isBusy,
                modifier = Modifier.testTag("backup_dialog_close_button"),
            ) {
                Text("Close")
            }
        },
    )

    if (showReplaceConfirmDialog && preview != null) {
        val targetPreview = preview!!
        AlertDialog(
            onDismissRequest = { showReplaceConfirmDialog = false },
            modifier = Modifier.testTag("confirm_replace_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text("Replace all current data?")
            },
            text = {
                Text(
                    "This will replace all existing loans, payments, and settings on this device with the backup (${targetPreview.totalLoans} loans, ${targetPreview.totalPayments} payments).\n\n" +
                        "Before replacing anything, LendBook will ask you to save a safety backup of your current data. If the safety backup is cancelled or fails, nothing will be replaced."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirmDialog = false
                        isBusy = true
                        pendingReplacePreview = targetPreview
                        scope.launch {
                            val result = runCatching { onBuildBackupJson() }
                            result.fold(
                                onSuccess = { (json, info) ->
                                    pendingSafetyExport = PendingExportPayload(json, info)
                                    safetyBackupLauncher.launch(
                                        LendBookBackupManager.suggestedBackupFileName("LendBook-Safety-Backup")
                                    )
                                },
                                onFailure = { err ->
                                    isBusy = false
                                    pendingReplacePreview = null
                                    statusMessage = BackupStatusMessage(
                                        tone = BannerTone.ERROR,
                                        text = "Could not create safety backup (${err.message ?: "error"}). Replace aborted.",
                                    )
                                },
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_replace_safety_backup_button"),
                ) {
                    Text("Save Safety Backup & Replace")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReplaceConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_replace_dialog_button"),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun RestoreModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

private fun formatDisplayTimestamp(isoUtc: String): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(isoUtc) ?: return isoUtc
        val out = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        out.format(date)
    }.getOrElse { isoUtc }
}
