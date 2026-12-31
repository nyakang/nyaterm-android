package com.nyakang.nyaterm.ui.tunnels

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.PortForwardFamily
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.ui.components.*

internal class ForwardDraft(initial: PortForwardProfile? = null) {
    var remote by mutableStateOf(initial?.remote ?: false)
    var publicBind by mutableStateOf(initial?.publicBind ?: false)
    var family by mutableStateOf(initial?.family ?: PortForwardFamily.IPV4)
    var listen by mutableStateOf(initial?.listenPort?.toString().orEmpty())
    var target by mutableStateOf(initial?.targetHost ?: "127.0.0.1")
    var port by mutableStateOf(initial?.targetPort?.toString().orEmpty())

    fun profile(enabled: Boolean): PortForwardProfile? {
        val listenPort = listen.toIntOrNull() ?: return null
        val targetPort = port.toIntOrNull() ?: return null
        return try {
            PortForwardProfile(
                enabled, remote, listenPort, target.trim().removeSurrounding("[", "]"),
                targetPort, family, publicBind,
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

@Composable
internal fun familyLabel(family: PortForwardFamily): String = stringResource(
    when (family) {
        PortForwardFamily.IPV4 -> R.string.host_forward_ipv4
        PortForwardFamily.IPV6 -> R.string.host_forward_ipv6
        PortForwardFamily.DUAL -> R.string.host_forward_dual
    }
)

@Composable
internal fun ForwardFields(draft: ForwardDraft) {
    NyaTermSwitchPreference(
        title = stringResource(R.string.host_forward_remote),
        checked = draft.remote,
        onCheckedChange = { draft.remote = it },
        icon = Icons.Outlined.SwapHoriz,
    )
    NyaTermSwitchPreference(
        title = stringResource(R.string.host_forward_public),
        summary = stringResource(R.string.forward_warning),
        checked = draft.publicBind,
        onCheckedChange = { draft.publicBind = it },
        icon = Icons.Outlined.Settings,
    )
    TunnelChoice(
        stringResource(R.string.host_forward_family),
        PortForwardFamily.entries.map { familyLabel(it) },
        draft.family.ordinal,
    ) { draft.family = PortForwardFamily.entries[it] }
    NyaTermTextField(
        draft.listen, { draft.listen = it }, stringResource(R.string.host_forward_listen_port),
        modifier = Modifier.fillMaxWidth(), numeric = true,
    )
    NyaTermTextField(
        draft.target, { draft.target = it }, stringResource(R.string.host_forward_target_host),
        modifier = Modifier.fillMaxWidth(),
    )
    NyaTermTextField(
        draft.port, { draft.port = it }, stringResource(R.string.host_forward_target_port),
        modifier = Modifier.fillMaxWidth(), numeric = true,
    )
}

@Composable
private fun TunnelChoice(title: String, items: List<String>, index: Int, onSelect: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    NyaTermListItem(
        title = title, summary = items.getOrNull(index),
        onClick = { show = true }, enabled = items.isNotEmpty(),
    )
    NyaTermSingleChoiceDialog(
        show = show && items.isNotEmpty(), title = title, items = items, selectedIndex = index,
        onSelected = { onSelect(it); show = false }, onDismiss = { show = false },
        dismissLabel = stringResource(R.string.close), useWindowDialog = true,
    )
}

@Composable
internal fun TunnelEditor(
    initial: Tunnel?,
    hosts: List<HostProfile>,
    sessions: List<LiveSession>,
    onSave: (Tunnel) -> Unit,
    onDismiss: () -> Unit,
) {
    val draft = remember { ForwardDraft(initial?.profile) }
    var automatic by remember { mutableStateOf(initial?.profile?.enabled ?: true) }
    var temporary by remember { mutableStateOf(initial?.temporary ?: hosts.isEmpty()) }
    var hostId by remember { mutableStateOf(initial?.hostId ?: hosts.firstOrNull()?.id) }
    var sessionId by remember { mutableStateOf(initial?.sessionId ?: sessions.firstOrNull()?.id) }
    val host = hosts.find { it.id == hostId }
    val session = sessions.find { it.id == sessionId }
    val profile = draft.profile(automatic)
    val owner = if (temporary) session?.id else host?.id
    val conflict = profile != null && if (temporary) {
        session?.rules?.keys.orEmpty().any {
            it != initial?.profile?.runtime() && it.conflicts(profile.runtime())
        } || hosts.find { it.id == session?.hostId }?.portForwards.orEmpty().any {
            it.runtime() == profile.runtime()
        }
    } else {
        host?.portForwards.orEmpty().any {
            !(initial != null && initial.hostId == hostId && initial.profile == it) && it.runtime().conflicts(profile.runtime())
        }
    }
    NyaTermDialog(
        show = true,
        title = stringResource(if (initial == null) R.string.tunnel_new else R.string.tunnel_edit),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = profile != null && owner != null && !conflict,
        onDismiss = onDismiss,
        onConfirm = {
            if (owner != null && profile != null && !conflict) {
                onSave(Tunnel(if (temporary) null else owner, if (temporary) owner else null, profile))
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (initial == null && hosts.isNotEmpty() && sessions.isNotEmpty()) {
                NyaTermSwitchPreference(
                    title = stringResource(R.string.tunnel_temporary),
                    checked = temporary,
                    onCheckedChange = { temporary = it },
                    icon = Icons.Outlined.SwapHoriz,
                )
            }
            if (temporary) {
                if (initial == null) {
                    TunnelChoice(
                        stringResource(R.string.tunnel_session),
                        sessions.map { it.label }, sessions.indexOf(session),
                    ) { sessionId = sessions[it].id }
                } else {
                    NyaTermText(session?.label ?: stringResource(R.string.session_status_closed))
                }
            } else {
                TunnelChoice(
                    stringResource(R.string.tunnel_host),
                    hosts.map { "${it.name} · ${it.hostname}:${it.port}" }, hosts.indexOf(host),
                ) { hostId = hosts[it].id }
                NyaTermSwitchPreference(
                    title = stringResource(R.string.tunnel_auto),
                    checked = automatic,
                    onCheckedChange = { automatic = it },
                    icon = Icons.Outlined.Settings,
                )
            }
            ForwardFields(draft)
            if (conflict || (profile == null && draft.listen.isNotEmpty() && draft.port.isNotEmpty())) {
                NyaTermText(
                    stringResource(if (conflict) R.string.tunnel_conflict else R.string.tunnel_invalid),
                    tone = NyaTermTextTone.ERROR,
                )
            }
            NyaTermText(stringResource(R.string.forward_hint), role = NyaTermTextRole.BODY_SMALL)
        }
    }
}
