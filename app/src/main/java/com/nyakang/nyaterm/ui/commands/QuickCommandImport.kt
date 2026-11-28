package com.nyakang.nyaterm.ui.commands

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.backup.NyaBackupImportError
import com.nyakang.nyaterm.core.backup.NyaBackupImportException
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun QuickCommandConflictChoice(mode: QuickCommandMergeMode, enabled: Boolean = true, onChange: (QuickCommandMergeMode) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val options = listOf(stringResource(R.string.qc_skip), stringResource(R.string.qc_overwrite), stringResource(R.string.qc_keep_both))
    NyaTermTextButton(stringResource(R.string.qc_conflicts) + ": " + options[mode.ordinal], { choosing = true }, enabled = enabled)
    NyaTermSingleChoiceDialog(choosing, stringResource(R.string.qc_conflicts), options, mode.ordinal,
        onSelected = { onChange(QuickCommandMergeMode.entries[it]); choosing = false }, onDismiss = { choosing = false },
        dismissLabel = stringResource(R.string.close), useWindowDialog = true)
}

@Composable
internal fun QuickCommandImport(uri: Uri, current: QuickCommandLibrary, workspace: NyaTermWorkspaceViewModel, onClose: () -> Unit) {
    var password by remember(uri) { mutableStateOf("") }
    var preview by remember(uri) { mutableStateOf<QuickCommandLibrary?>(null) }
    var selected by remember(uri) { mutableStateOf<Set<String?>>(emptySet()) }
    var mode by remember { mutableStateOf(QuickCommandMergeMode.SKIP_EXISTING) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var outcome by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val scope = rememberCoroutineScope()
    outcome?.let { result ->
        QuickCommandFullScreen(stringResource(R.string.qc_import), onClose) {
            NyaTermText(stringResource(R.string.qc_import_done, result.first, result.second, result.third))
            Spacer(Modifier.weight(1f))
            NyaTermPrimaryButton(stringResource(R.string.qc_close), onClose, Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }
        return
    }
    val selection = remember(preview, selected) { preview?.selectCategories(selected, includeDescendants = false) }
    val duplicateCount = selection?.commands?.count { candidate -> current.commands.any { it.id == candidate.id } } ?: 0
    QuickCommandFullScreen(stringResource(R.string.qc_import), { if (!busy) onClose() }) {
        NyaTermText(stringResource(R.string.qc_import_hint), role = NyaTermTextRole.BODY_SMALL)
        if (preview == null) {
            NyaTermTextField(password, { password = it }, stringResource(R.string.hosts_import_master_password), Modifier.fillMaxWidth(), enabled = !busy, visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.weight(1f))
        } else {
            val library = preview!!
            NyaTermText(stringResource(R.string.qc_import_summary, library.commands.size, library.categories.size))
            NyaTermText(stringResource(R.string.qc_import_selected, selection!!.commands.size, duplicateCount, selection.commands.count { QuickCommandTemplate.issue(it) != null }), role = NyaTermTextRole.CAPTION)
            QuickCommandConflictChoice(mode, !busy) { mode = it }
            Row {
                NyaTermTextButton(stringResource(R.string.qc_select_all), { selected = library.categories.map { it.id }.toSet() + null }, enabled = !busy)
                NyaTermTextButton(stringResource(R.string.qc_select_none), { selected = emptySet() }, enabled = !busy)
            }
            LazyColumn(Modifier.weight(1f)) {
                item {
                    NyaTermListItem((if (null in selected) "✓ " else "") + stringResource(R.string.qc_uncategorized), enabled = !busy,
                        onClick = { selected = if (null in selected) selected - null else selected + null })
                }
                items(library.categories, key = { it.id }) { category ->
                    val subtree = library.categorySubtree(category.id)
                    val allSelected = selected.containsAll(subtree)
                    val mark = if (allSelected) "✓ " else if (subtree.any { it in selected }) "− " else ""
                    NyaTermListItem(mark + library.categoryPath(category.id), enabled = !busy,
                        onClick = { selected = if (allSelected) selected - subtree else selected + subtree })
                }
                items(selection.commands, key = { "command:" + it.id }) { command ->
                    NyaTermText(command.label, Modifier.padding(vertical = 4.dp), role = NyaTermTextRole.BODY_SMALL)
                }
            }
        }
        error?.let { NyaTermText(stringResource(it), tone = NyaTermTextTone.ERROR) }
        NyaTermPrimaryButton(stringResource(if (busy) R.string.qc_busy else if (preview == null) R.string.qc_decode else R.string.hosts_import_action), {
            scope.launch {
                busy = true; error = null
                try {
                    if (preview == null) {
                        val library = workspace.previewQuickCommands(uri, password)
                        preview = library
                        selected = library.categories.map { it.id }.toSet() + null
                        password = ""
                    } else {
                        val selectedLibrary = requireNotNull(selection)
                        val added = workspace.importQuickCommands(selectedLibrary, mode)
                        val updated = if (mode == QuickCommandMergeMode.OVERWRITE) selectedLibrary.commands.size - added else 0
                        val skipped = if (mode == QuickCommandMergeMode.SKIP_EXISTING) selectedLibrary.commands.size - added else 0
                        outcome = Triple(added, updated, skipped)
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    error = when ((e as? NyaBackupImportException)?.reason) {
                        NyaBackupImportError.WRONG_PASSWORD -> R.string.qc_password_error
                        NyaBackupImportError.COMMANDS_MISSING -> R.string.qc_missing
                        NyaBackupImportError.AMBIGUOUS_COMMANDS -> R.string.qc_ambiguous
                        else -> if (preview == null) R.string.qc_file_error else R.string.qc_save_error
                    }
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth().padding(bottom = 8.dp), enabled = !busy && if (preview == null) password.isNotBlank() else selection!!.commands.isNotEmpty() || selection.categories.isNotEmpty())
    }
}
