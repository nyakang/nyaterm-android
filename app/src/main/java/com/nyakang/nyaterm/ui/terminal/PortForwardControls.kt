package com.nyakang.nyaterm.ui.terminal

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.PortForward
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PortForwardControls(controller: TerminalSession, connected: Boolean) {
    val forwards by controller.portForwards.collectAsStateWithLifecycle()
    var remote by remember { mutableStateOf(false) }
    var listen by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("127.0.0.1") }
    var port by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val rule = runCatching { PortForward(remote, listen.toInt(), target, port.toInt()) }.getOrNull()
    fun operation(block: suspend () -> Unit) { scope.launch {
        busy = true; error = null
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message } finally { busy = false }
    } }
    NyaTermText(stringResource(R.string.forward_title), role = NyaTermTextRole.SECTION)
    NyaTermText(stringResource(R.string.forward_hint), role = NyaTermTextRole.BODY_SMALL)
    forwards.forEach { forward ->
        Row {
            NyaTermText(forward.label, Modifier.weight(1f), role = NyaTermTextRole.BODY_SMALL)
            NyaTermTextButton(stringResource(R.string.close), { operation { controller.removePortForward(forward) } }, enabled = !busy)
        }
    }
    Row {
        NyaTermTextButton((if (!remote) "✓ " else "") + stringResource(R.string.forward_local), { remote = false })
        NyaTermTextButton((if (remote) "✓ " else "") + stringResource(R.string.forward_remote), { remote = true })
    }
    NyaTermTextField(listen, { listen = it }, stringResource(R.string.forward_listen), Modifier.fillMaxWidth())
    NyaTermTextField(target, { target = it }, stringResource(R.string.forward_target), Modifier.fillMaxWidth())
    NyaTermTextField(port, { port = it }, stringResource(R.string.forward_port), Modifier.fillMaxWidth())
    NyaTermTextButton(stringResource(R.string.forward_add), { rule?.let { operation { controller.addPortForward(it) } } }, enabled = connected && rule != null && !busy)
    error?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
}
