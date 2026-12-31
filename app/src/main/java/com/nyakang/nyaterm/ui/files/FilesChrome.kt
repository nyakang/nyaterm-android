package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.files.RemoteFileCapabilities
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermDropdownMenu
import com.nyakang.nyaterm.ui.components.NyaTermAddIcon
import com.nyakang.nyaterm.ui.components.NyaTermFab
import com.nyakang.nyaterm.ui.components.NyaTermHorizontalDivider
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermTextField

@Composable
internal fun FilesEntryActionDialog(
    entry: RemoteFileEntry?,
    onDismiss: () -> Unit,
    renameName: String,
    onRenameNameChange: (String) -> Unit,
    renameEnabled: Boolean,
    capabilities: RemoteFileCapabilities,
    onRename: (RemoteFileEntry, String) -> Unit,
    onDelete: (RemoteFileEntry) -> Unit,
    onDownload: (RemoteFileEntry) -> Unit,
    onEdit: (RemoteFileEntry) -> Unit,
    onPermissions: (RemoteFileEntry) -> Unit,
    onCopyPath: (String) -> Unit,
) {
    var isRenaming by remember(entry) { mutableStateOf(false) }
    val renameFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    NyaTermDialog(
        show = entry != null,
        title = if (isRenaming) stringResource(R.string.files_rename) else entry?.name.orEmpty(),
        confirmLabel = if (isRenaming) stringResource(R.string.files_rename) else stringResource(R.string.close),
        dismissLabel = stringResource(R.string.close),
        onConfirm = {
            if (isRenaming) entry?.let { onRename(it, renameName) } else onDismiss()
        },
        onDismiss = {
            isRenaming = false
            onDismiss()
        },
        confirmEnabled = !isRenaming || (renameName.isNotBlank() && renameEnabled),
        showDismissButton = isRenaming,
    ) {
        entry?.let { target ->
            if (isRenaming) {
                NyaTermTextField(
                    value = renameName,
                    onValueChange = onRenameNameChange,
                    label = stringResource(R.string.files_name),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(renameFocusRequester),
                )
                LaunchedEffect(isRenaming) {
                    if (isRenaming) {
                        renameFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }
            } else {
                NyaTermListItem(
                    title = stringResource(if (target.isSymbolicLink) R.string.mode_link else R.string.mode_title),
                    summary = if (capabilities.chmod && target.permissions >= 0) null
                        else stringResource(R.string.files_exec_metadata_unavailable),
                    icon = Icons.Outlined.Description,
                    enabled = capabilities.chmod && target.permissions >= 0,
                    onClick = { onPermissions(target) },
                )
                if (!target.isDirectory) {
                    NyaTermListItem(
                        title = stringResource(R.string.editor_edit),
                        summary = if (capabilities.edit && target.sizeBytes >= 0 && target.modifiedTimeSeconds >= 0)
                            null else stringResource(R.string.files_exec_metadata_unavailable),
                        icon = Icons.Outlined.Edit,
                        enabled = capabilities.edit && target.sizeBytes >= 0 && target.modifiedTimeSeconds >= 0,
                        onClick = { onEdit(target) },
                    )
                    NyaTermListItem(title = stringResource(R.string.files_download), icon = Icons.Outlined.Download, onClick = { onDownload(target) })
                }
                NyaTermListItem(
                    title = stringResource(R.string.files_rename),
                    icon = Icons.Outlined.Edit,
                    onClick = {
                        onRenameNameChange(target.name)
                        isRenaming = true
                    },
                )
                NyaTermListItem(title = stringResource(R.string.files_delete), icon = Icons.Outlined.DeleteOutline, onClick = { onDelete(target) })
                NyaTermHorizontalDivider()
                NyaTermListItem(
                    title = stringResource(R.string.files_properties),
                    summary = stringResource(R.string.files_properties_summary, formatBytes(target.sizeBytes), permissionString(target.permissions)),
                    icon = Icons.Outlined.ContentCopy,
                    trailingText = stringResource(R.string.files_copy_path),
                    onClick = { onCopyPath(target.path.value) },
                )
            }
        }
    }
}

@Composable
internal fun FilesCreateFab(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onNewFile: () -> Unit,
    onNewFolder: () -> Unit,
    onUploadFiles: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        NyaTermFab(onClick = { expanded = true }, enabled = enabled) {
            NyaTermAddIcon(stringResource(R.string.files_create), enabled = enabled)
        }
        NyaTermDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(220.dp),
        ) {
            NyaTermListItem(
                title = stringResource(R.string.files_upload_files),
                icon = Icons.Outlined.UploadFile,
                onClick = {
                    expanded = false
                    onUploadFiles()
                },
            )
            NyaTermHorizontalDivider()
            NyaTermListItem(
                title = stringResource(R.string.files_new_file),
                icon = Icons.Outlined.Description,
                onClick = {
                    expanded = false
                    onNewFile()
                },
            )
            NyaTermListItem(
                title = stringResource(R.string.files_new_folder),
                icon = Icons.Outlined.CreateNewFolder,
                onClick = {
                    expanded = false
                    onNewFolder()
                },
            )
        }
    }
}
