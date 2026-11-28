package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.text.format.Formatter
import com.nyakang.nyaterm.core.files.FileTransferDirection
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.FileTransferStatus
import com.nyakang.nyaterm.core.files.FileTransferTask

@Composable
internal fun FilesTransfersDialog(
    show: Boolean,
    tasks: List<FileTransferTask>,
    onDismiss: () -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClear: () -> Unit,
    onCancelAll: () -> Unit,
) {
    val context = LocalContext.current
    NyaTermDialog(
        show = show,
        title = stringResource(R.string.files_transfers),
        confirmLabel = stringResource(R.string.close),
        dismissLabel = stringResource(R.string.files_clear_finished),
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismissButton = false,
    ) {
        if (tasks.isEmpty()) {
            NyaTermText(stringResource(R.string.files_no_transfers))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tasks.asReversed(), key = FileTransferTask::id) { task ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        NyaTermText(task.name)
                        NyaTermText(
                            stringResource(if (task.direction == FileTransferDirection.UPLOAD) R.string.files_direction_upload else R.string.files_direction_download) +
                                " · " + listOfNotNull(task.hostLabel, task.remotePath.value).joinToString(" "),
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                        val status = when (task.status) {
                            FileTransferStatus.QUEUED -> R.string.files_transfer_queued
                            FileTransferStatus.RUNNING -> R.string.files_transfer_running
                            FileTransferStatus.FINALIZING -> R.string.files_transfer_finalizing
                            FileTransferStatus.COMPLETED -> R.string.files_transfer_completed
                            FileTransferStatus.FAILED -> R.string.files_transfer_failed
                            FileTransferStatus.CANCELED -> R.string.files_transfer_canceled
                            FileTransferStatus.CANCELING -> R.string.files_transfer_canceling
                        }
                        if (task.status == FileTransferStatus.RUNNING || task.status == FileTransferStatus.COMPLETED) {
                            val total = task.totalBytes
                            if (total != null && total > 0) androidx.compose.material3.LinearProgressIndicator(
                                progress = { (task.transferredBytes.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            else if (task.status == FileTransferStatus.RUNNING) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (task.status == FileTransferStatus.RUNNING && task.bytesPerSecond > 0) {
                                val eta = total?.let { ((it - task.transferredBytes).coerceAtLeast(0) / task.bytesPerSecond) }
                                NyaTermText(formatBytes(task.bytesPerSecond) + "/s" + (eta?.let { " · " + stringResource(R.string.files_eta, it) } ?: ""), role = NyaTermTextRole.CAPTION)
                            }
                        }
                        val progress = task.totalBytes?.takeIf { it > 0 }?.let {
                            " · ${(task.transferredBytes.toDouble() / it * 100).toInt().coerceIn(0, 100)}%"
                        }.orEmpty()
                        NyaTermText(
                            stringResource(status) + progress,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                        NyaTermText(
                            Formatter.formatFileSize(context, task.transferredBytes) +
                                (task.totalBytes?.let { " / " + Formatter.formatFileSize(context, it) } ?: ""),
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                        if ((task.status == FileTransferStatus.FAILED || task.status == FileTransferStatus.CANCELED) && !task.retryAvailable) {
                            NyaTermText(stringResource(R.string.files_retry_reconnect), role = NyaTermTextRole.BODY_SMALL)
                        }
                        task.errorMessage?.let {
                            NyaTermText(it, role = NyaTermTextRole.BODY_SMALL)
                        }
                        Row {
                            when (task.status) {
                                FileTransferStatus.QUEUED, FileTransferStatus.RUNNING, FileTransferStatus.FINALIZING ->
                                    NyaTermTextButton(stringResource(R.string.files_cancel_transfer), { onCancel(task.id) })
                                FileTransferStatus.FAILED, FileTransferStatus.CANCELED ->
                                    NyaTermTextButton(stringResource(R.string.files_retry_transfer), { onRetry(task.id) }, enabled = task.retryAvailable)
                                else -> Unit
                            }
                        }
                    }
                }
            }
            if (tasks.any { it.status.isActive && it.status != FileTransferStatus.CANCELING }) {
                NyaTermTextButton(stringResource(R.string.files_cancel_all_transfers), onCancelAll)
            }
            NyaTermTextButton(stringResource(R.string.files_clear_finished), onClear)
        }
    }
}
