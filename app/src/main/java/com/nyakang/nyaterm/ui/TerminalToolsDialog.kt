package com.nyakang.nyaterm.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.CommandSnippet
import com.nyakang.nyaterm.core.terminal.TerminalSession
import org.json.JSONArray

@Composable
internal fun TerminalToolsDialog(show: Boolean, controller: TerminalSession, connected: Boolean, onDismiss: () -> Unit) {
    var query by remember(controller) { mutableStateOf("") }
    var transcript by remember(controller) { mutableStateOf("") }
    var template by remember(controller) { mutableStateOf("") }
    val values = remember(controller) { mutableStateMapOf<String, String>() }
    val preferences = LocalContext.current.getSharedPreferences("terminal_snippets", Context.MODE_PRIVATE)
    var snippets by remember { mutableStateOf(runCatching {
        val array = JSONArray(preferences.getString("items", "[]"))
        List(array.length()) { array.getString(it) }
    }.getOrDefault(emptyList())) }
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
            NyaTermText(stringResource(R.string.terminal_snippets), role = NyaTermTextRole.SECTION)
            NyaTermText(stringResource(R.string.terminal_snippet_hint), role = NyaTermTextRole.BODY_SMALL)
            snippets.forEach { snippet ->
                Row {
                    NyaTermTextButton(snippet.take(50), { template = snippet; values.clear() }, Modifier.weight(1f))
                    NyaTermTextButton("×", {
                        snippets = snippets - snippet
                        preferences.edit().putString("items", JSONArray(snippets).toString()).apply()
                    })
                }
            }
            NyaTermTextField(template, { template = it }, stringResource(R.string.terminal_snippet_template), Modifier.fillMaxWidth(), singleLine = false)
            if (!CommandSnippet.validTemplate(template)) NyaTermText(stringResource(R.string.terminal_snippet_invalid), tone = NyaTermTextTone.ERROR)
            CommandSnippet.parameters(template).forEach { name ->
                NyaTermTextField(values[name].orEmpty(), { values[name] = it }, name, Modifier.fillMaxWidth())
            }
            Row {
                NyaTermTextButton(stringResource(R.string.save), {
                    snippets = (snippets + template).distinct().takeLast(50)
                    preferences.edit().putString("items", JSONArray(snippets).toString()).apply()
                }, enabled = template.isNotBlank())
                NyaTermTextButton(stringResource(R.string.terminal_preview_paste), {
                    controller.requestPaste(CommandSnippet.expand(template, CommandSnippet.parameters(template).associateWith { values[it].orEmpty() }))
                    onDismiss()
                }, enabled = connected && template.isNotBlank() && CommandSnippet.validTemplate(template) && values.values.none { '\u0000' in it || '\u001b' in it })
            }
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
