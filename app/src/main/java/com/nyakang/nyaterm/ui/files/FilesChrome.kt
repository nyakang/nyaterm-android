package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermDialog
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
    onRename: (RemoteFileEntry, String) -> Unit,
    onDelete: (RemoteFileEntry) -> Unit,
    onDownload: (RemoteFileEntry) -> Unit,
    onEdit: (RemoteFileEntry) -> Unit,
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
                if (!target.isDirectory) {
                    NyaTermListItem(title = stringResource(R.string.editor_edit), icon = Icons.Outlined.Edit, onClick = { onEdit(target) })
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
                    icon = Icons.Outlined.Description,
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
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(
                    if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    CircleShape,
                )
                .clickable(enabled = enabled) { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.files_create),
                modifier = Modifier.size(30.dp),
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (expanded) {
            Popup(
                alignment = Alignment.BottomEnd,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(220.dp)) {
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
    }
}
