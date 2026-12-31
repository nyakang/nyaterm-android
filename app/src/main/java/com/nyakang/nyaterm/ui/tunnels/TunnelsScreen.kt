package com.nyakang.nyaterm.ui.tunnels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.core.terminal.*
import com.nyakang.nyaterm.core.workspace.SavedForward
import com.nyakang.nyaterm.ui.components.*
import com.nyakang.nyaterm.ui.sessions.SessionReconnectDialog
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class Tunnel(val hostId: String?, val sessionId: String?, val profile: PortForwardProfile) {
    init { require((hostId == null) != (sessionId == null)) }
    val temporary get() = sessionId != null
    fun belongsTo(session: LiveSession) = if (temporary) session.id == sessionId else session.hostId == hostId
    fun saved() = hostId?.let { SavedForward(it, profile) }
}

internal data class LiveSession(
    val id: String,
    val hostId: String?,
    val label: String,
    val controller: TerminalSession,
    val rules: Map<PortForward, ForwardStatus>,
)

// Session changes must finish even if the pager disposes the screen mid-operation.
private fun TerminalSessionViewModel.runForward(block: suspend () -> Unit) {
    viewModelScope.launch {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // SessionForwarding exposes the failure on the rule. Workspace writes publish errors globally.
        }
    }
}

@Composable
private fun liveTunnelSessions(
    sessions: List<TerminalSessionSnapshot>,
    sessionLabels: Map<String, String>,
    viewModel: TerminalSessionViewModel,
): List<LiveSession> =
    sessions.filter { it.status == TerminalSessionStatus.RUNNING }.mapNotNull { session ->
        val controller = viewModel.controller(session.id) ?: return@mapNotNull null
        key(session.id) {
            val rules by controller.portForwards.collectAsStateWithLifecycle()
            val label = sessionLabels[session.id] ?: session.title
            LiveSession(session.id, session.sourceHostId, "$label · ${session.id.take(6)}", controller, rules)
        }
    }

internal data class TunnelCounts(val running: Int, val failed: Int)

internal fun tunnelCounts(statuses: List<ForwardStatus>) =
    TunnelCounts(statuses.count { it.running }, statuses.count { it.error != null })

private fun List<LiveSession>.counts() = tunnelCounts(flatMap { it.rules.values })

@Composable
internal fun TunnelsAction(
    sessions: List<TerminalSessionSnapshot>,
    sessionLabels: Map<String, String>,
    viewModel: TerminalSessionViewModel,
    onClick: () -> Unit,
) {
    val counts = liveTunnelSessions(sessions, sessionLabels, viewModel).counts()
    val failed = counts.failed > 0
    val description = stringResource(R.string.tunnel_running_count, counts.running) +
        if (failed) " · " + stringResource(R.string.tunnel_failed_count, counts.failed) else ""
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = description }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NyaTermIcon(
            Icons.Outlined.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tone = NyaTermTextTone.ACCENT,
        )
        NyaTermText(stringResource(R.string.nav_tunnels), tone = NyaTermTextTone.ACCENT)
        if (counts.running > 0) NyaTermText("· ${counts.running}", tone = NyaTermTextTone.ACCENT)
        if (failed) {
            NyaTermIcon(
                Icons.Outlined.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tone = NyaTermTextTone.ERROR,
            )
            NyaTermText(counts.failed.toString(), tone = NyaTermTextTone.ERROR)
        }
    }
}

@Composable
internal fun TunnelsScreen(
    padding: PaddingValues,
    hosts: List<HostProfile>,
    sessions: List<TerminalSessionSnapshot>,
    sessionLabels: Map<String, String>,
    viewModel: TerminalSessionViewModel,
    onUpdate: suspend (SavedForward?, SavedForward?) -> Unit,
    onResolveIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onBack: (() -> Unit)? = null,
) {
    val live = liveTunnelSessions(sessions, sessionLabels, viewModel)
    val saved = hosts.flatMap { host -> host.portForwards.map { Tunnel(host.id, null, it) } }
    val savedKeys = saved.mapTo(mutableSetOf()) { it.hostId to it.profile.runtime() }
    val temporary = live.flatMap { session ->
        session.rules.keys.filterNot { (session.hostId to it) in savedKeys }
            .map { Tunnel(null, session.id, it.profile()) }
    }
    val rules = saved + temporary
    val counts = live.counts()
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Tunnel?>(null) }
    var deleting by remember { mutableStateOf<Tunnel?>(null) }
    var connecting by remember { mutableStateOf<Tunnel?>(null) }

    fun update(old: Tunnel?, new: Tunnel?) {
        viewModel.runForward {
            val owner = old ?: new ?: return@runForward
            if (!owner.temporary) onUpdate(old?.saved(), new?.saved())
            if (old == null) {
                // A new preset applies at login. A session-only rule starts immediately.
                if (owner.temporary) live.find(owner::belongsTo)?.controller?.addPortForward(owner.profile.runtime())
                return@runForward
            }
            val previous = old.profile.runtime()
            val replacement = new?.takeIf { it.hostId == old.hostId }?.profile?.runtime()
            if (previous == replacement) return@runForward
            live.filter(old::belongsTo).forEach { session ->
                viewModel.runForward { session.controller.replacePortForward(previous, replacement) }
            }
        }
    }

    val canAdd = hosts.isNotEmpty() || live.isNotEmpty()
    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(stringResource(R.string.nav_tunnels), onBack = onBack) {
                NyaTermIconButton(
                    onClick = { editing = null; editorOpen = true },
                    enabled = canAdd,
                ) { NyaTermIcon(Icons.Outlined.Add, stringResource(R.string.tunnel_new)) }
            }
        },
    ) { insets ->
        if (rules.isEmpty()) {
            NyaTermPageEmptyState(
                title = stringResource(if (canAdd) R.string.tunnel_empty else R.string.tunnel_no_host),
                summary = stringResource(R.string.forward_hint),
                icon = Icons.Outlined.SwapHoriz,
                modifier = Modifier.padding(insets).padding(horizontal = 24.dp),
                action = {
                    if (canAdd) NyaTermPrimaryButton(
                        stringResource(R.string.tunnel_new),
                        { editing = null; editorOpen = true },
                        leadingIcon = Icons.Outlined.Add,
                    )
                },
            )
            return@NyaTermPageFrame
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = insets.calculateTopPadding() + 12.dp,
                bottom = insets.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NyaTermText(
                    stringResource(R.string.tunnel_running_count, counts.running) +
                        "  ·  " + stringResource(R.string.tunnel_failed_count, counts.failed),
                    role = NyaTermTextRole.SECTION,
                )
            }
            items(rules) { tunnel ->
                val host = hosts.find { it.id == tunnel.hostId }
                val owners = live.filter(tunnel::belongsTo)
                val latest = host?.let { h -> sessions.lastOrNull { it.sourceHostId == h.id } }
                TunnelCard(
                    tunnel, host?.name ?: owners.firstOrNull()?.label.orEmpty(), owners, latest,
                    onEdit = { editing = tunnel; editorOpen = true },
                    onDelete = { deleting = tunnel },
                    onConnect = { connecting = tunnel },
                    onToggle = { session, running ->
                        viewModel.runForward {
                            val rule = tunnel.profile.runtime()
                            if (running) session.controller.removePortForward(rule, forget = false)
                            else session.controller.addPortForward(rule)
                        }
                    },
                )
            }
        }
    }
    if (editorOpen) {
        TunnelEditor(
            editing, hosts, live,
            onSave = { update(editing, it); editorOpen = false },
            onDismiss = { editorOpen = false },
        )
    }
    deleting?.let { tunnel ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.tunnel_delete),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.close),
            onConfirm = { update(tunnel, null); deleting = null },
            onDismiss = { deleting = null },
        ) { NyaTermText(tunnel.profile.runtime().label) }
    }
    connecting?.let { tunnel ->
        val host = hosts.find { it.id == tunnel.hostId && tunnel.profile in it.portForwards }
        if (host != null) SessionReconnectDialog(
            host = host,
            forTunnel = true,
            onResolveIdentity = onResolveIdentity,
            onConnect = { target, identity ->
                val once = target.portForwards.map {
                    if (it == tunnel.profile) it.copy(enabled = true) else it
                }
                viewModel.createHostSession(target.copy(portForwards = once), identity)
            },
            onDismiss = { connecting = null },
        )
    }
}

@Composable
private fun TunnelCard(
    tunnel: Tunnel,
    title: String,
    owners: List<LiveSession>,
    latest: TerminalSessionSnapshot?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onConnect: () -> Unit,
    onToggle: (LiveSession, Boolean) -> Unit,
) {
    val profile = tunnel.profile
    val rule = profile.runtime()
    val mode = when {
        tunnel.temporary -> R.string.tunnel_temporary
        profile.enabled -> R.string.tunnel_auto
        else -> R.string.tunnel_manual
    }
    val direction = stringResource(if (rule.remote) R.string.forward_remote else R.string.forward_local)
    val busy = owners.any { it.rules[rule]?.busy == true }
    NyaTermCard(Modifier.fillMaxWidth()) {
        NyaTermListItem(
            title = title,
            summary = "$direction · ${familyLabel(profile.family)} · ${stringResource(mode)}",
        )
        NyaTermText(rule.route, Modifier.padding(horizontal = 16.dp))
        if (owners.isEmpty()) {
            val pending = latest?.status == TerminalSessionStatus.STARTING
            val failed = latest?.status == TerminalSessionStatus.FAILED
            NyaTermListItem(
                title = stringResource(when {
                    pending -> R.string.session_status_connecting
                    failed -> R.string.session_status_failed
                    else -> R.string.tunnel_stopped
                }),
                summary = if (failed) latest.errorMessage else null,
                trailingContent = {
                    NyaTermTextButton(stringResource(R.string.tunnel_connect), onConnect, enabled = !pending)
                },
            )
        }
        owners.forEach { session ->
            val state = session.rules[rule] ?: ForwardStatus()
            val status = when {
                state.busy -> R.string.session_status_connecting
                state.running -> R.string.session_status_running
                state.error != null -> R.string.session_status_failed
                else -> R.string.tunnel_stopped
            }
            val action = when {
                state.running -> R.string.tunnel_stop
                state.error != null -> R.string.tunnel_retry
                else -> R.string.tunnel_start
            }
            NyaTermListItem(
                title = stringResource(status),
                summary = if (owners.size > 1) session.label else null,
                trailingContent = {
                    NyaTermTextButton(
                        stringResource(action), { onToggle(session, state.running) }, enabled = !state.busy,
                    )
                },
            )
            state.error?.let {
                NyaTermText(it, Modifier.padding(horizontal = 16.dp), NyaTermTextRole.BODY_SMALL, NyaTermTextTone.ERROR)
            }
        }
        NyaTermHorizontalDivider(Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NyaTermTextButton(stringResource(R.string.hosts_edit), onEdit, Modifier.weight(1f), enabled = !busy)
            NyaTermTextButton(stringResource(R.string.delete), onDelete, Modifier.weight(1f), enabled = !busy)
        }
    }
}
