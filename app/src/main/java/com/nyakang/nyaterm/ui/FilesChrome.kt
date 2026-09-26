package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.FileTransferDirection
import com.nyakang.nyaterm.core.files.FileTransferStatus
import com.nyakang.nyaterm.core.files.FileTransferTask
import com.nyakang.nyaterm.core.files.RemoteFileEntry

private const val MAX_VISIBLE_TRANSFERS = 5

@Composable
internal fun FilesTransferDialog(
    show: Boolean,
    tasks: List<FileTransferTask>,
    onDismiss: () -> Unit,
    onCancel: (String) -> Unit,
    onClearFinished: () -> Unit,
) {
    val visibleTasks = tasks.takeLast(MAX_VISIBLE_TRANSFERS).reversed()
    val hasFinished = tasks.any {
        it.status == FileTransferStatus.COMPLETED ||
            it.status == FileTransferStatus.FAILED ||
            it.status == FileTransferStatus.CANCELED
    }
    NyaTermDialog(
        show = show,
        title = stringResource(R.string.files_transfers),
        confirmLabel = stringResource(R.string.close),
        dismissLabel = stringResource(R.string.close),
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismissButton = false,
    ) {
        if (visibleTasks.isEmpty()) {
            NyaTermText(
                text = stringResource(R.string.files_no_transfers),
                tone = NyaTermTextTone.SECONDARY,
            )
        } else {
            visibleTasks.forEachIndexed { index, task ->
                if (index > 0) {
                    NyaTermHorizontalDivider()
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    NyaTermText(
                        text = task.name,
                        role = NyaTermTextRole.SECTION,
                        maxLines = 1,
                    )
                    val direction = when (task.direction) {
                        FileTransferDirection.UPLOAD -> stringResource(R.string.files_upload)
                        FileTransferDirection.DOWNLOAD -> stringResource(R.string.files_download)
                    }
                    val status = when (task.status) {
                        FileTransferStatus.QUEUED -> stringResource(R.string.files_transfer_queued)
                        FileTransferStatus.RUNNING -> stringResource(R.string.files_transfer_running)
                        FileTransferStatus.COMPLETED -> stringResource(R.string.files_transfer_completed)
                        FileTransferStatus.FAILED -> stringResource(R.string.files_transfer_failed)
                        FileTransferStatus.CANCELED -> stringResource(R.string.files_transfer_canceled)
                    }
                    val progress = task.totalBytes
                        ?.takeIf { it > 0L }
                        ?.let { total ->
                            "${formatBytes(task.transferredBytes)} / ${formatBytes(total)}"
                        }
                        ?: formatBytes(task.transferredBytes)
                    NyaTermText(
                        text = "$direction · $status · $progress",
                        role = NyaTermTextRole.BODY_SMALL,
                        tone = NyaTermTextTone.SECONDARY,
                    )
                    if (task.status == FileTransferStatus.RUNNING) {
                        val total = task.totalBytes
                        if (total != null && total > 0L) {
                            LinearProgressIndicator(
                                progress = {
                                    (task.transferredBytes.toFloat() / total.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            IconButton(onClick = { onCancel(task.id) }, modifier = Modifier.align(Alignment.CenterEnd)) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.files_cancel_transfer),
                                )
                            }
                        }
                    }
                    task.errorMessage?.takeIf(String::isNotBlank)?.let { message ->
                        NyaTermText(
                            text = message,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.ERROR,
                        )
                    }
                }
            }
            if (tasks.size > visibleTasks.size) {
                NyaTermText(
                    text = stringResource(
                        R.string.files_more_transfers,
                        tasks.size - visibleTasks.size,
                    ),
                    role = NyaTermTextRole.CAPTION,
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
            if (hasFinished) {
                NyaTermTextButton(
                    text = stringResource(R.string.files_clear_finished),
                    onClick = onClearFinished,
                )
            }
        }
    }
}

@Composable
internal fun FilesEntryActionDialog(
    entry: RemoteFileEntry?,
    onDismiss: () -> Unit,
    onRename: (RemoteFileEntry) -> Unit,
    onDelete: (RemoteFileEntry) -> Unit,
    onDownload: (RemoteFileEntry) -> Unit,
) {
    NyaTermDialog(
        show = entry != null,
        title = entry?.name.orEmpty(),
        confirmLabel = stringResource(R.string.close),
        dismissLabel = stringResource(R.string.close),
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismissButton = false,
    ) {
        entry?.let { target ->
            if (!target.isDirectory) {
                NyaTermListItem(
                    title = stringResource(R.string.files_download),
                    icon = Icons.Outlined.Download,
                    onClick = { onDownload(target) },
                )
            }
            NyaTermListItem(
                title = stringResource(R.string.files_rename),
                icon = Icons.Outlined.Edit,
                onClick = { onRename(target) },
            )
            NyaTermListItem(
                title = stringResource(R.string.files_delete),
                icon = Icons.Outlined.DeleteOutline,
                onClick = { onDelete(target) },
            )
            NyaTermHorizontalDivider()
            NyaTermListItem(
                title = stringResource(R.string.files_properties),
                summary = stringResource(
                    R.string.files_properties_summary,
                    formatBytes(target.sizeBytes),
                    permissionString(target.permissions),
                ),
                icon = Icons.Outlined.Description,
            )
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
