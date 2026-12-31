package com.nyakang.nyaterm.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.auth.copySensitive
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SessionReconnectDialog(
    host: HostProfile,
    onResolveIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onConnect: suspend (HostProfile, ResolvedSshIdentity) -> Unit,
    onDismiss: () -> Unit,
    forTunnel: Boolean = false,
) {
    var identity by remember(host) { mutableStateOf<ResolvedSshIdentity?>(null) }
    var password by remember(host) { mutableStateOf("") }
    var loading by remember(host) { mutableStateOf(true) }
    var connecting by remember(host) { mutableStateOf(false) }
    var error by remember(host) { mutableStateOf<String?>(null) }
    var retry by remember(host) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(host, retry) {
        loading = true
        error = null
        try {
            identity = onResolveIdentity(host)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: failure.javaClass.simpleName
        } finally {
            loading = false
        }
    }
    DisposableEffect(identity) {
        val resolved = identity
        onDispose { resolved?.clearSensitiveData() }
    }
    val needsPassword = (identity?.auth as? ResolvedSshAuth.Password)?.secret == null &&
        identity?.auth is ResolvedSshAuth.Password

    val action = if (forTunnel) R.string.tunnel_connect else R.string.session_reconnect
    NyaTermDialog(
        show = true,
        title = stringResource(action),
        confirmLabel = stringResource(if (connecting) R.string.session_status_connecting else action),
        dismissLabel = stringResource(R.string.close),
        // This dialog is also opened above terminal routes, outside Miuix's Scaffold.
        useWindowDialog = true,
        confirmEnabled = !loading && !connecting && identity != null && (!needsPassword || password.isNotEmpty()),
        onDismiss = { if (!connecting) onDismiss() },
        onConfirm = {
            val resolved = identity ?: return@NyaTermDialog
            if (loading || connecting) return@NyaTermDialog
            connecting = true
            error = null
            scope.launch {
                val copied = resolved.copySensitive()
                val attempt = if (needsPassword) {
                    copied.copy(auth = ResolvedSshAuth.Password(password.toByteArray(Charsets.UTF_8), false))
                } else copied
                var transferred = false
                try {
                    onConnect(if (forTunnel || host.startup.onReconnect) host else host.copy(startup = host.startup.copy(enabled = false)), attempt)
                    transferred = true
                    password = ""
                    onDismiss()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: failure.javaClass.simpleName
                } finally {
                    if (!transferred) attempt.clearSensitiveData()
                    connecting = false
                }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            NyaTermText(host.name, role = NyaTermTextRole.SECTION)
            NyaTermText(
                text = host.launchSpec().copy(username = identity?.username ?: host.username).let {
                    "${it.destination}:${it.port}"
                },
                role = NyaTermTextRole.BODY_SMALL,
            )
            NyaTermText(stringResource(if (forTunnel) R.string.tunnel_connect_summary else R.string.session_reconnect_summary), tone = NyaTermTextTone.SECONDARY)
            if (host.tmuxSession != null) NyaTermText("tmux: ${host.tmuxSession}\n" + stringResource(R.string.ssh_tmux_hint), role = NyaTermTextRole.BODY_SMALL)
            if (loading) NyaTermText(stringResource(R.string.session_loading_credentials))
            if (needsPassword) {
                NyaTermTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.hosts_connect_password),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !connecting,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
            error?.let {
                NyaTermText(it, tone = NyaTermTextTone.ERROR)
                if (identity == null) {
                    NyaTermTextButton(stringResource(R.string.session_retry_credentials), { retry++ }, enabled = !loading)
                }
            }
        }
    }
}
