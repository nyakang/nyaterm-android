package com.nyakang.nyaterm.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.backup.NyaBackupImportError
import com.nyakang.nyaterm.core.backup.NyaBackupImportException
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.host.HostProfile
import kotlinx.coroutines.launch

@Composable
internal fun HostConnectionDialog(
    host: HostProfile?,
    onDismiss: () -> Unit,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onOpenHost: suspend (HostProfile, ResolvedSshIdentity) -> Unit,
) {
    var connectionPassword by remember(host?.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    NyaTermDialog(
        show = host != null,
        title = host?.let {
            stringResource(R.string.hosts_connect_title, it.name)
        } ?: "",
        confirmLabel = stringResource(R.string.hosts_connect_action),
        dismissLabel = stringResource(R.string.close),
        onDismiss = {
            connectionPassword = ""
            onDismiss()
        },
        onConfirm = {
            val target = host ?: return@NyaTermDialog
            scope.launch {
                val resolved = runCatching {
                    onResolveHostIdentity(target)
                }.getOrElse {
                    ResolvedSshIdentity(
                        username = target.username.ifBlank { "root" },
                        auth = ResolvedSshAuth.Password(
                            secret = null,
                            allowRuntimePrompt = true,
                        ),
                    )
                }
                onOpenHost(
                    target,
                    resolved.copy(
                        auth = ResolvedSshAuth.Password(
                            secret = connectionPassword.toByteArray(Charsets.UTF_8),
                            allowRuntimePrompt = false,
                        ),
                    ),
                )
                connectionPassword = ""
                onDismiss()
            }
        },
    ) {
        host?.let { target ->
            NyaTermText(
                text = buildString {
                    if (target.username.isNotBlank()) append(target.username).append('@')
                    append(target.hostname).append(':').append(target.port)
                },
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
        NyaTermTextField(
            value = connectionPassword,
            onValueChange = { connectionPassword = it },
            label = stringResource(R.string.hosts_connect_password),
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
    }
}

@Composable
internal fun HostsImportDialog(
    uri: Uri?,
    onDismiss: () -> Unit,
    onImportBackup: suspend (Uri, String) -> NyaBackupImportResult,
) {
    var importPassword by remember(uri) { mutableStateOf("") }
    var importInProgress by remember(uri) { mutableStateOf(false) }
    var importErrorRes by remember(uri) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun errorResource(error: Throwable): Int {
        val reason = (error as? NyaBackupImportException)?.reason
        return when (reason) {
            NyaBackupImportError.WRONG_PASSWORD -> R.string.hosts_import_error_password
            NyaBackupImportError.NO_SSH_HOSTS -> R.string.hosts_import_error_no_ssh
            NyaBackupImportError.FILE_TOO_LARGE -> R.string.hosts_import_error_too_large
            NyaBackupImportError.READ_FAILED -> R.string.hosts_import_error_read
            NyaBackupImportError.CREDENTIALS_FAILED -> R.string.hosts_import_error_credentials
            NyaBackupImportError.INVALID_FILE,
            NyaBackupImportError.SNAPSHOT_MISSING,
            null,
            -> R.string.hosts_import_error_invalid
        }
    }

    NyaTermDialog(
        show = uri != null,
        title = stringResource(R.string.hosts_import_nya_title),
        confirmLabel = if (importInProgress) {
            stringResource(R.string.hosts_importing)
        } else {
            stringResource(R.string.hosts_import_action)
        },
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = importPassword.isNotBlank() && !importInProgress,
        onDismiss = {
            if (!importInProgress) {
                importPassword = ""
                importErrorRes = null
                onDismiss()
            }
        },
        onConfirm = {
            val importUri = uri ?: return@NyaTermDialog
            importInProgress = true
            importErrorRes = null
            scope.launch {
                runCatching {
                    onImportBackup(importUri, importPassword)
                }.onSuccess { result ->
                    importPassword = ""
                    Toast.makeText(
                        context,
                        resources.getString(
                            R.string.hosts_import_success,
                            result.hosts.size,
                            result.skippedConnections,
                            result.passwordsByHostId.size +
                                result.accounts.size +
                                result.sshKeys.size + result.otpAccounts.size,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                    onDismiss()
                }.onFailure { error ->
                    importErrorRes = errorResource(error)
                }
                importInProgress = false
            }
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_import_nya_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        NyaTermTextField(
            value = importPassword,
            onValueChange = {
                importPassword = it
                importErrorRes = null
            },
            label = stringResource(R.string.hosts_import_master_password),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            enabled = !importInProgress,
            visualTransformation = PasswordVisualTransformation(),
        )
        LaunchedEffect(uri) {
            if (uri != null) {
                focusRequester.requestFocus()
                withFrameNanos { }
                keyboardController?.show()
            }
        }
        importErrorRes?.let { errorRes ->
            NyaTermText(
                text = stringResource(errorRes),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }
}

@Composable
internal fun ClearHostsDialog(
    show: Boolean,
    hasHosts: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    NyaTermDialog(
        show = show,
        title = stringResource(R.string.hosts_clear_title),
        confirmLabel = stringResource(R.string.hosts_clear_action),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = hasHosts,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_clear_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }
}

@Composable
internal fun DeleteHostDialog(
    host: HostProfile?,
    onDismiss: () -> Unit,
    onConfirm: (HostProfile) -> Unit,
) {
    NyaTermDialog(
        show = host != null,
        title = stringResource(R.string.hosts_delete_title),
        confirmLabel = stringResource(R.string.hosts_delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            host?.let(onConfirm)
        },
    ) {
        NyaTermText(
            text = stringResource(
                R.string.hosts_delete_summary,
                host?.name.orEmpty(),
            ),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }
}

@Composable
internal fun MoveHostCategoryDialog(
    host: HostProfile?,
    categories: List<String>,
    onDismiss: () -> Unit,
    onMove: (HostProfile, String?) -> Unit,
) {
    val items = listOf(stringResource(R.string.hosts_uncategorized)) + categories
    val selectedIndex = host?.category
        ?.let { category -> categories.indexOf(category) + 1 }
        ?.takeIf { it > 0 }
        ?: 0

    NyaTermSingleChoiceDialog(
        show = host != null,
        title = stringResource(R.string.hosts_move_category),
        items = items,
        selectedIndex = selectedIndex,
        onSelected = { index ->
            host?.let { target ->
                onMove(target, if (index == 0) null else categories[index - 1])
            }
        },
        onDismiss = onDismiss,
        dismissLabel = stringResource(R.string.close),
    )
}

@Composable
internal fun HostCategoryManagerDialog(
    show: Boolean,
    initialCategory: String?,
    hosts: List<HostProfile>,
    categories: List<String>,
    selectedCategory: String?,
    onSelectedCategoryChange: (String?) -> Unit,
    onReplaceHosts: (List<HostProfile>) -> Unit,
    onReplaceCategories: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var editingCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryDraft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(show, initialCategory) {
        if (show) {
            editingCategory = initialCategory
            categoryDraft = initialCategory.orEmpty()
        }
    }

    val normalizedCategoryDraft = categoryDraft.trim()
    val categoryDraftValid = normalizedCategoryDraft.isNotEmpty() &&
        (
            editingCategory?.equals(normalizedCategoryDraft, ignoreCase = true) == true ||
                categories.none { it.equals(normalizedCategoryDraft, ignoreCase = true) }
            )

    NyaTermDialog(
        show = show,
        title = stringResource(R.string.hosts_categories_manage),
        confirmLabel = stringResource(
            if (editingCategory == null) {
                R.string.hosts_category_add
            } else {
                R.string.hosts_category_save
            }
        ),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = categoryDraftValid,
        onDismiss = {
            editingCategory = null
            categoryDraft = ""
            onDismiss()
        },
        onConfirm = {
            val newName = categoryDraft.trim()
            val oldName = editingCategory
            if (newName.isNotEmpty()) {
                if (oldName == null) {
                    if (categories.none { it.equals(newName, ignoreCase = true) }) {
                        onReplaceCategories(categories + newName)
                    }
                } else if (newName != oldName) {
                    onReplaceHosts(
                        hosts.map { host ->
                            if (host.category == oldName) host.copy(category = newName) else host
                        }
                    )
                    onReplaceCategories(
                        categories
                            .map { if (it == oldName) newName else it }
                            .distinct()
                    )
                    if (selectedCategory == oldName) {
                        onSelectedCategoryChange(newName)
                    }
                }
            }
            editingCategory = null
            categoryDraft = ""
            onDismiss()
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_categories_hint),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        NyaTermTextField(
            value = categoryDraft,
            onValueChange = { categoryDraft = it },
            label = stringResource(R.string.hosts_category_name),
            modifier = Modifier.fillMaxWidth(),
        )
        if (categories.isEmpty()) {
            NyaTermText(
                text = stringResource(R.string.hosts_categories_empty),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                categories.forEach { category ->
                    NyaTermListItem(
                        title = category,
                        trailingText = hosts.count { it.category == category }.toString(),
                        onClick = {
                            editingCategory = category
                            categoryDraft = category
                        },
                    )
                }
            }
        }
        editingCategory?.let { category ->
            NyaTermSecondaryButton(
                text = stringResource(R.string.hosts_category_delete),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onReplaceHosts(
                        hosts.map { host ->
                            if (host.category == category) host.copy(category = null) else host
                        }
                    )
                    onReplaceCategories(categories.filterNot { it == category })
                    if (selectedCategory == category) {
                        onSelectedCategoryChange(null)
                    }
                    editingCategory = null
                    categoryDraft = ""
                },
            )
        }
    }
}
