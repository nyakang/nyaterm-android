package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FilesHostPicker(
    hosts: List<HostProfile>,
    sessions: List<TerminalSessionSnapshot>,
    errorMessage: String?,
    padding: PaddingValues,
    onConnect: (HostProfile) -> Unit,
    onConnectSession: (String) -> Unit,
) {
    val activeSessions = sessions.filter {
        it.status == TerminalSessionStatus.STARTING || it.status == TerminalSessionStatus.RUNNING
    }
    if (hosts.isEmpty() && activeSessions.isEmpty()) {
        NyaTermPageEmptyState(
            title = stringResource(R.string.files_no_hosts_title),
            summary = stringResource(R.string.files_no_hosts_summary),
            icon = Icons.Outlined.Folder,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = padding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = padding.calculateBottomPadding(),
                ),
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 12.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "intro") {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NyaTermText(
                    text = stringResource(R.string.files_choose_host),
                    role = NyaTermTextRole.SECTION,
                )
                NyaTermText(
                    text = stringResource(R.string.files_choose_host_summary),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
        }
        errorMessage?.let { message ->
            item(key = "error") {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NyaTermText(
                            text = stringResource(R.string.files_connect_failed),
                            role = NyaTermTextRole.SECTION,
                            tone = NyaTermTextTone.ERROR,
                        )
                        NyaTermText(
                            text = message,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                    }
                }
            }
        }
        if (activeSessions.isNotEmpty()) {
            item(key = "sessions-title") {
                NyaTermText(
                    text = stringResource(R.string.files_active_sessions),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    role = NyaTermTextRole.SECTION,
                )
            }
            items(activeSessions, key = { "session-${it.id}" }) { session ->
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermListItem(
                        title = session.launchSpec.destination,
                        summary = buildString {
                            session.currentRemoteDirectory?.let {
                                append(it)
                                append(" · ")
                            }
                            append(sessionStatusText(session))
                        },
                        icon = Icons.Outlined.Terminal,
                        onClick = { onConnectSession(session.id) },
                    )
                }
            }
        }
        if (hosts.isNotEmpty()) {
            item(key = "hosts-title") {
                NyaTermText(
                    text = stringResource(R.string.files_saved_hosts),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    role = NyaTermTextRole.SECTION,
                )
            }
        }
        items(hosts, key = { it.id }) { host ->
            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermListItem(
                    title = host.name,
                    summary = buildString {
                        if (host.username.isNotBlank()) append(host.username).append('@')
                        append(host.hostname).append(':').append(host.port)
                    },
                    leadingContent = {
                        HostIcon(
                            iconKey = host.icon,
                            modifier = Modifier.size(30.dp),
                        )
                    },
                    onClick = { onConnect(host) },
                )
            }
        }
    }
}

@Composable
internal fun FilesConnectingState(
    host: HostProfile?,
    padding: PaddingValues,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                top = padding.calculateTopPadding(),
                end = 24.dp,
                bottom = padding.calculateBottomPadding(),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.height(18.dp))
        NyaTermText(
            text = stringResource(R.string.files_connecting, host?.name.orEmpty()),
            role = NyaTermTextRole.SECTION,
        )
        Spacer(modifier = Modifier.height(6.dp))
        NyaTermText(
            text = stringResource(R.string.files_connecting_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        Spacer(modifier = Modifier.height(18.dp))
        NyaTermTextButton(
            text = stringResource(R.string.close),
            onClick = onCancel,
        )
    }
}

@Composable
internal fun FilesPathBar(
    path: String,
    canNavigateUp: Boolean,
    onNavigateUp: () -> Unit,
    onEditPath: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesHeaderButton(
            icon = Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(R.string.files_up),
            enabled = canNavigateUp,
            onClick = onNavigateUp,
        )
        NyaTermText(
            text = path,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .clickable(onClick = onEditPath),
            role = NyaTermTextRole.BODY_SMALL,
            maxLines = 1,
        )
    }
}

@Composable
internal fun FilesDirectoryContent(
    entries: List<RemoteFileEntry>,
    isLoading: Boolean,
    errorMessage: String?,
    padding: PaddingValues,
    onEntryClick: (RemoteFileEntry) -> Unit,
    onEntryLongClick: (RemoteFileEntry) -> Unit,
    onDismissError: () -> Unit,
) {
    if (entries.isEmpty() && !isLoading && errorMessage == null) {
        NyaTermPageEmptyState(
            title = stringResource(R.string.files_folder_empty_title),
            summary = stringResource(R.string.files_folder_empty_summary),
            icon = Icons.Outlined.Folder,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = padding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = padding.calculateBottomPadding(),
                ),
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            top = padding.calculateTopPadding() + 8.dp,
            end = 12.dp,
            bottom = padding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        errorMessage?.let { message ->
            item(key = "error") {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            NyaTermText(
                                text = stringResource(R.string.files_operation_failed),
                                role = NyaTermTextRole.SECTION,
                                tone = NyaTermTextTone.ERROR,
                            )
                            NyaTermText(
                                text = message,
                                role = NyaTermTextRole.BODY_SMALL,
                                tone = NyaTermTextTone.SECONDARY,
                            )
                        }
                        FilesHeaderButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close),
                            onClick = onDismissError,
                        )
                    }
                }
            }
        }

        if (isLoading) {
            item(key = "loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        }

        items(
            items = entries,
            key = { it.path.value },
            contentType = { if (it.isDirectory) "directory" else "file" },
        ) { entry ->
            NyaTermListItem(
                title = entry.name,
                summary = fileSummary(entry),
                icon = if (entry.isDirectory) {
                    Icons.Outlined.Folder
                } else {
                    Icons.AutoMirrored.Outlined.InsertDriveFile
                },
                onClick = { onEntryClick(entry) },
                onLongClick = { onEntryLongClick(entry) },
            )
        }
    }
}

@Composable
internal fun FilesHeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(23.dp),
            tone = if (enabled) NyaTermTextTone.PRIMARY else NyaTermTextTone.SECONDARY,
        )
    }
}

internal fun fileSummary(entry: RemoteFileEntry): String {
    val modified = runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(entry.modifiedTimeSeconds * 1000L))
    }.getOrDefault("")
    return if (entry.isDirectory) {
        modified
    } else {
        listOf(formatBytes(entry.sizeBytes), modified)
            .filter(String::isNotBlank)
            .joinToString(" · ")
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex++
    }
    return if (value >= 10 || value % 1.0 == 0.0) {
        "%.0f %s".format(value, units[unitIndex])
    } else {
        "%.1f %s".format(value, units[unitIndex])
    }
}

internal fun permissionString(permissions: Int): String =
    (permissions and 0x1FF).toString(8).padStart(3, '0')
