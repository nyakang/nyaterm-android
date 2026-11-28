package com.nyakang.nyaterm.ui.terminal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole

@Composable
internal fun TerminalToolsDialog(show: Boolean, controller: TerminalSession, connected: Boolean, onDismiss: () -> Unit) {
    var query by remember(controller) { mutableStateOf("") }
    var transcript by remember(controller) { mutableStateOf("") }
    LaunchedEffect(show, controller) { if (show) transcript = controller.transcriptSnapshot() }
    NyaTermDialog(show, stringResource(R.string.terminal_tools), stringResource(R.string.close), stringResource(R.string.close),
        onConfirm = onDismiss, onDismiss = onDismiss, showDismissButton = false, useWindowDialog = true) {
        Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NyaTermTextField(query, { query = it }, stringResource(R.string.terminal_search), Modifier.fillMaxWidth())
            if (query.isNotBlank()) {
                val matches = remember(transcript, query) { transcript.lineSequence().mapIndexedNotNull { index, line ->
                    if (line.contains(query, ignoreCase = true)) "${index + 1}: $line" else null
                }.toList() }
                NyaTermText(stringResource(R.string.terminal_match_count, matches.size), role = NyaTermTextRole.CAPTION)
                SelectionContainer { NyaTermText(matches.take(100).joinToString("\n"), role = NyaTermTextRole.BODY_SMALL) }
            }
            PortForwardControls(controller, connected)

        }
    }
}

@Composable
internal fun TerminalPasteDialog(controller: TerminalSession, connected: Boolean) {
    val pending by controller.pendingPaste.collectAsStateWithLifecycle()
    var input by remember(pending) { mutableStateOf(pending.orEmpty()) }
    NyaTermDialog(pending != null, stringResource(R.string.terminal_preview_paste), stringResource(R.string.terminal_insert), stringResource(R.string.close),
        onConfirm = { controller.cancelPaste(); controller.emulator.paste(input) }, onDismiss = controller::cancelPaste,
        confirmEnabled = connected && input.isNotEmpty(), useWindowDialog = true) {
        NyaTermText(stringResource(R.string.terminal_paste_hint), role = NyaTermTextRole.BODY_SMALL)
        NyaTermTextField(input, { input = it }, stringResource(R.string.terminal_paste_text), Modifier.fillMaxWidth().heightIn(max = 300.dp), singleLine = false)
    }
}
