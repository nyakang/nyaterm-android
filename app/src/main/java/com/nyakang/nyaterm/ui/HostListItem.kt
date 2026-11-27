package com.nyakang.nyaterm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.HostProfile

@Composable
internal fun HostListItem(
    host: HostProfile,
    onToggleFavorite: () -> Unit,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onCopyConnectionInfo: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember(host.id) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
        NyaTermListItem(
            title = (if (host.favorite) "★ " else "") + host.name,
            summary = buildString {
                if (host.username.isNotBlank()) append(host.username).append('@')
                append(host.hostname).append(':').append(host.port)
            },
            leadingContent = {
                HostIcon(
                    iconKey = host.icon,
                    modifier = Modifier.size(24.dp),
                )
            },
            onClick = onConnect,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuExpanded = true
            },
            trailingContent = {
                HostItemOverflowButton(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    onConnect = onConnect,
                    favorite = host.favorite,
                    onToggleFavorite = onToggleFavorite,
                    onEdit = onEdit,
                    onDuplicate = onDuplicate,
                    onMove = onMove,
                    onCopyConnectionInfo = onCopyConnectionInfo,
                    onDelete = onDelete,
                )
            },
        )
    }
}

@Composable
private fun HostItemOverflowButton(
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onCopyConnectionInfo: () -> Unit,
    onDelete: () -> Unit,
) {
    val yOffset = with(LocalDensity.current) { 42.dp.roundToPx() }

    Box {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clickable { onExpandedChange(true) },
            contentAlignment = Alignment.Center,
        ) {
            NyaTermIcon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.hosts_more_actions),
                modifier = Modifier.size(22.dp),
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, yOffset),
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(224.dp)) {
                    NyaTermListItem(
                        title = stringResource(if (favorite) R.string.host_unfavorite else R.string.host_favorite),
                        onClick = { onExpandedChange(false); onToggleFavorite() },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_connect_action),
                        onClick = {
                            onExpandedChange(false)
                            onConnect()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_edit),
                        onClick = {
                            onExpandedChange(false)
                            onEdit()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_duplicate),
                        onClick = {
                            onExpandedChange(false)
                            onDuplicate()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_move_category),
                        onClick = {
                            onExpandedChange(false)
                            onMove()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_copy_connection),
                        onClick = {
                            onExpandedChange(false)
                            onCopyConnectionInfo()
                        },
                    )
                    NyaTermHorizontalDivider()
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_delete),
                        onClick = {
                            onExpandedChange(false)
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
