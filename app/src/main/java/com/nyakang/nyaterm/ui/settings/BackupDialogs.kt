package com.nyakang.nyaterm.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.backup.*
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.commands.QuickCommandConflictChoice
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BackupExportDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onExport: suspend (Uri, String) -> Unit,
) {
    var password by remember(show) { mutableStateOf("") }
    var repeated by remember(show) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember(show) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            if (uri == null) busy = false
            else
                scope.launch {
                    try {
                        onExport(uri, password)
                        Toast.makeText(context, R.string.backup_export_success, Toast.LENGTH_LONG)
                            .show()
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.message
                    } finally {
                        busy = false
                        password = ""
                        repeated = ""
                    }
                }
        }
    NyaTermDialog(
        show,
        stringResource(R.string.backup_export),
        stringResource(if (busy) R.string.backup_busy else R.string.backup_export),
        stringResource(R.string.close),
        onConfirm = {
            busy = true
            launcher.launch("nyaterm-${java.time.LocalDate.now()}.nyaa")
        },
        onDismiss = { if (!busy) onDismiss() },
        confirmEnabled = !busy && password.trim().length >= 12 && password == repeated,
    ) {
        NyaTermText(stringResource(R.string.backup_scope), role = NyaTermTextRole.BODY_SMALL)
        NyaTermTextField(
            password,
            { password = it },
            stringResource(R.string.hosts_import_master_password),
            Modifier.fillMaxWidth(),
            enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
        )
        NyaTermTextField(
            repeated,
            { repeated = it },
            stringResource(R.string.backup_repeat_password),
            Modifier.fillMaxWidth(),
            enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
        )
        error?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
    }
}

@Composable
internal fun HostsImportDialog(
    uri: Uri?,
    onDismiss: () -> Unit,
    onImportBackup: suspend (Uri, String) -> NyaBackupImportResult,
    onApplyBackup: suspend (NyaBackupImportResult, BackupMergeMode) -> Unit,
    existingHosts: List<HostProfile>,
    existingAccounts: List<com.nyakang.nyaterm.core.auth.SavedAccount>,
) {
    var password by remember(uri) { mutableStateOf("") }
    var preview by remember(uri) { mutableStateOf<NyaBackupImportResult?>(null) }
    var mode by remember(uri) { mutableStateOf(BackupMergeMode.KEEP_BOTH) }
    var busy by remember(uri) { mutableStateOf(false) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    NyaTermDialog(
        uri != null,
        stringResource(R.string.backup_preview),
        stringResource(
            if (busy) R.string.backup_busy
            else if (preview == null) R.string.backup_preview else R.string.hosts_import_action
        ),
        stringResource(R.string.close),
        onConfirm = {
            scope.launch {
                busy = true
                error = null
                try {
                    val result = preview
                    if (result == null) {
                        preview = onImportBackup(requireNotNull(uri), password)
                        password = ""
                    } else {
                        onApplyBackup(result, mode)
                        preview = null
                        onDismiss()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message
                } finally {
                    busy = false
                }
            }
        },
        onDismiss = {
            if (!busy) {
                preview = null
                password = ""
                onDismiss()
            }
        },
        confirmEnabled = !busy && (preview != null || password.isNotBlank()),
    ) {
        Column(
            Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NyaTermText(
                stringResource(R.string.backup_import_hint),
                role = NyaTermTextRole.BODY_SMALL,
            )
            if (preview == null)
                NyaTermTextField(
                    password,
                    { password = it },
                    stringResource(R.string.hosts_import_master_password),
                    Modifier.fillMaxWidth(),
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                )
            preview?.let { result ->
                NyaTermText(
                    stringResource(
                        R.string.backup_preview_summary,
                        result.hosts.size,
                        result.accounts.size,
                        result.sshKeys.size,
                        result.otpAccounts.size,
                    )
                )
                result.quickCommands?.let { commands ->
                    NyaTermText(stringResource(R.string.qc_import_summary, commands.commands.size, commands.categories.size))
                    if (mode == BackupMergeMode.REPLACE_ALL) {
                        NyaTermText(stringResource(R.string.qc_full_replace), tone = NyaTermTextTone.ERROR)
                    } else QuickCommandConflictChoice(result.commandMergeMode, !busy) { preview = result.copy(commandMergeMode = it) }
                }
                val conflicts =
                    result.hosts.count { candidate ->
                        val endpoint =
                            backupEndpoint(
                                candidate,
                                result.accounts
                                    .firstOrNull { it.id == candidate.auth.accountId }
                                    ?.username,
                            )
                        existingHosts.any {
                            backupEndpoint(
                                it,
                                existingAccounts
                                    .firstOrNull { account -> account.id == it.auth.accountId }
                                    ?.username,
                            ) == endpoint
                        }
                    }
                NyaTermText(
                    stringResource(R.string.backup_conflicts, conflicts),
                    role = NyaTermTextRole.CAPTION,
                )
                BackupMergeMode.entries.forEach { option ->
                    NyaTermTextButton(
                        (if (mode == option) "✓ " else "") +
                            stringResource(
                                when (option) {
                                    BackupMergeMode.KEEP_BOTH -> R.string.backup_keep_both
                                    BackupMergeMode.SKIP_EXISTING -> R.string.backup_skip_existing
                                    BackupMergeMode.REPLACE_ALL -> R.string.backup_replace_all
                                }
                            ),
                        { mode = option },
                        enabled = !busy,
                    )
                }
                if (mode == BackupMergeMode.REPLACE_ALL)
                    NyaTermText(
                        stringResource(R.string.backup_replace_warning),
                        tone = NyaTermTextTone.ERROR,
                    )
                result.hosts.forEach {
                    NyaTermText(
                        "${it.name} · ${it.username}@${it.hostname}:${it.port}",
                        role = NyaTermTextRole.BODY_SMALL,
                    )
                }
            }
            error?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
        }
    }
}
