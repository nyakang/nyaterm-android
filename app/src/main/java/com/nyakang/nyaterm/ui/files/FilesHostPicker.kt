package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.hosts.HostIcon
import com.nyakang.nyaterm.ui.sessions.sessionStatusText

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
            modifier =
                Modifier.fillMaxSize()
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
        contentPadding =
            PaddingValues(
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
                        summary =
                            buildString {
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
                    summary =
                        buildString {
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
        modifier =
            Modifier.fillMaxSize()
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
