package com.nyakang.nyaterm.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.ui.components.EmptyPage
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermHorizontalDivider
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermTextButton

@Composable
internal fun SessionsScreen(
    padding: PaddingValues,
    sessions: List<TerminalSessionSnapshot>,
    onOpen: (String) -> Unit,
    onOpenFiles: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onRemoveSession: (String) -> Unit,
    onReconnect: (String) -> Unit,
    reconnectableSessionIds: Set<String>,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (sessions.isEmpty()) {
        EmptyPage(
            padding = padding,
            pageTitle = stringResource(R.string.sessions_title),
            title = stringResource(R.string.no_sessions),
            summary = stringResource(R.string.no_sessions_summary),
            icon = Icons.Outlined.Terminal,
            actions = actions,
        )
        return
    }

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = stringResource(R.string.sessions_title), actions = actions)
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = contentPadding.calculateTopPadding() + 16.dp,
                end = 16.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(sessions, key = { it.id }) { session ->
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermListItem(
                        title = session.title,
                        summary = buildString {
                            append(session.launchSpec.displayCommand)
                            append(" · ")
                            append(sessionStatusText(session))
                        },
                        icon = Icons.Outlined.Terminal,
                    )
                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NyaTermPrimaryButton(
                            text = stringResource(R.string.session_open),
                            modifier = Modifier.weight(1f),
                            onClick = { onOpen(session.id) },
                        )
                        if (session.status == TerminalSessionStatus.EXITED ||
                            session.status == TerminalSessionStatus.FAILED ||
                            session.status == TerminalSessionStatus.CLOSED
                        ) {
                            NyaTermTextButton(
                                text = stringResource(R.string.session_reconnect),
                                modifier = Modifier.weight(1f),
                                onClick = { onReconnect(session.id) },
                                enabled = session.id in reconnectableSessionIds,
                            )
                            NyaTermSecondaryButton(
                                text = stringResource(R.string.session_remove),
                                modifier = Modifier.weight(1f),
                                onClick = { onRemoveSession(session.id) },
                            )
                        } else {
                            NyaTermTextButton(
                                text = stringResource(R.string.files_title),
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenFiles(session.id) },
                                enabled = session.status == TerminalSessionStatus.RUNNING,
                            )
                            NyaTermSecondaryButton(
                                text = stringResource(R.string.session_close),
                                modifier = Modifier.weight(1f),
                                onClick = { onCloseSession(session.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
