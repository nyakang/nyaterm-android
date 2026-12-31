package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.nyaTermTextColor

@Composable
internal fun FilesDirectoryContent(
    entries: List<RemoteFileEntry>,
    filtered: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    isLoading: Boolean,
    errorMessage: String?,
    padding: PaddingValues,
    onEntryClick: (RemoteFileEntry) -> Unit,
    onEntryLongClick: (RemoteFileEntry) -> Unit,
    onDismissError: () -> Unit,
    onEntryActions: (RemoteFileEntry) -> Unit = onEntryLongClick,
) {
    val viewport = Modifier.fillMaxSize()
        .padding(padding)
        .consumeWindowInsets(PaddingValues(bottom = padding.calculateBottomPadding()))
        .imePadding()
    if (entries.isEmpty() && !isLoading && errorMessage == null) {
        NyaTermPageEmptyState(
            title =
                stringResource(
                    if (filtered) R.string.files_no_matches
                    else R.string.files_folder_empty_title
                ),
            summary =
                stringResource(
                    if (filtered) R.string.files_filter_empty
                    else R.string.files_folder_empty_summary
                ),
            icon = Icons.Outlined.Folder,
            modifier = viewport.padding(horizontal = 24.dp),
        )
        return
    }

    LazyColumn(
        modifier = viewport,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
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
            val summary =
                remember(
                    entry.isDirectory,
                    entry.sizeBytes,
                    entry.modifiedTimeSeconds,
                ) {
                    fileSummary(entry)
                }
            val isSelected = entry.path.value in selectedPaths
            val accent = nyaTermTextColor(NyaTermTextTone.ACCENT)
            NyaTermListItem(
                modifier = Modifier.heightIn(min = 72.dp).clip(RoundedCornerShape(14.dp))
                    .then(if (isSelected) Modifier.background(accent.copy(alpha = 0.12f)) else Modifier)
                    .semantics { selected = isSelected },
                trailingContent = {
                    if (selectedPaths.isEmpty()) {
                        FilesHeaderButton(
                            Icons.Outlined.MoreVert,
                            stringResource(R.string.hosts_more_actions),
                            onClick = { onEntryActions(entry) },
                        )
                    }
                },
                title = entry.name,
                summary = summary,
                leadingContent = {
                    if (isSelected) {
                        NyaTermIcon(Icons.Outlined.CheckCircle, null, Modifier.size(24.dp), tint = accent)
                    } else Box(Modifier.size(24.dp)) {
                        NyaTermIcon(
                            imageVector = remoteFileIcon(entry),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = remoteFileIconTint(entry),
                        )
                        if (entry.isSymbolicLink && entry.linkTargetIsDirectory == true) {
                            NyaTermIcon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp).align(Alignment.BottomEnd),
                                tint = remoteFileIconTint(entry).copy(alpha = 0.85f),
                            )
                        }
                    }
                },
                onClick = { onEntryClick(entry) },
                onLongClick = { onEntryLongClick(entry) },
            )
        }
    }
}

@Composable
internal fun FilesHeaderButton(
    icon: ImageVector,
    contentDescription: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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
