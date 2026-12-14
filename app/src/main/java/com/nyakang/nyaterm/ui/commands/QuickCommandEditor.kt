package com.nyakang.nyaterm.ui.commands

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermSwitchPreference
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

@Composable
internal fun QuickCommandFullScreen(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                NyaTermPageHeader(title, onBack = onClose)
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            }
        }
    }
}

@Composable
internal fun quickCommandIssueText(issue: QuickCommandIssue): String = stringResource(when (issue) {
    QuickCommandIssue.EMPTY -> R.string.qc_issue_empty
    QuickCommandIssue.MODE -> R.string.qc_issue_mode
    QuickCommandIssue.SEGMENTED -> R.string.qc_issue_segmented
    QuickCommandIssue.PAUSE -> R.string.qc_issue_pause
    QuickCommandIssue.TEMPLATE -> R.string.qc_issue_template
})

@Composable
internal fun QuickCommandEditor(initial: QuickCommand, library: QuickCommandLibrary, workspace: NyaTermWorkspaceViewModel, onClose: () -> Unit, onDuplicate: () -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    var chooseCategory by remember { mutableStateOf(false) }
    var chooseMode by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val existing = library.commands.any { it.id == initial.id }
    val scope = rememberCoroutineScope()
    fun close() { if (!busy) { if (draft != initial) discard = true else onClose() } }
    fun action(block: suspend () -> Unit) {
        scope.launch {
            busy = true; failed = false
            try { block(); onClose() } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    QuickCommandFullScreen(stringResource(R.string.qc_edit), ::close) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NyaTermTextField(draft.label, { draft = draft.edit("label" to JsonPrimitive(it)) }, stringResource(R.string.qc_name), Modifier.fillMaxWidth(), enabled = !busy)
            NyaTermTextButton(library.categoryPath(draft.categoryId).ifEmpty { stringResource(R.string.qc_uncategorized) }, { chooseCategory = true }, enabled = !busy)
            NyaTermTextField(draft.description, { draft = draft.edit("description" to JsonPrimitive(it)) }, stringResource(R.string.qc_description), Modifier.fillMaxWidth(), enabled = !busy)
            NyaTermTextField(draft.command, { draft = draft.edit("command" to JsonPrimitive(it)) }, stringResource(R.string.qc_script), Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 480.dp), enabled = !busy, singleLine = false)
            NyaTermTextButton(stringResource(R.string.qc_mode) + ": " + stringResource(if (draft.executionMode == "append") R.string.qc_append else if (draft.executionMode == "execute") R.string.qc_execute else R.string.qc_unavailable), { chooseMode = true }, enabled = !busy)
            NyaTermSwitchPreference(stringResource(R.string.qc_pin), "", draft.pinned, { if (!busy) draft = draft.edit("pinned" to JsonPrimitive(it)) }, Icons.Outlined.PushPin)
            NyaTermSwitchPreference(stringResource(R.string.qc_direct), stringResource(R.string.qc_direct_hint), draft.directSend,
                { if (!busy) draft = draft.edit("direct_send" to JsonPrimitive(it)) }, Icons.Outlined.Terminal)
            NyaTermSwitchPreference(stringResource(R.string.qc_raw), stringResource(R.string.qc_raw_hint), draft.rawSend,
                { if (!busy) draft = draft.edit("raw_send" to JsonPrimitive(it)) }, Icons.Outlined.Terminal)
            if (draft.legacyShellParameters) NyaTermText(stringResource(R.string.qc_legacy), role = NyaTermTextRole.CAPTION)
            QuickCommandTemplate.issue(draft)?.let { NyaTermText(quickCommandIssueText(it), tone = NyaTermTextTone.ERROR) }
        }
        if (failed) NyaTermText(stringResource(R.string.qc_save_error), tone = NyaTermTextTone.ERROR)
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (existing) {
                NyaTermTextButton(stringResource(R.string.qc_delete), { delete = true }, enabled = !busy)
                NyaTermTextButton(stringResource(R.string.qc_copy), onDuplicate, enabled = !busy && draft == initial)
            }
            NyaTermPrimaryButton(stringResource(R.string.save), { action { workspace.saveQuickCommand(draft.edit("label" to JsonPrimitive(draft.label.trim()))) } },
                Modifier.weight(1f), enabled = !busy && draft.label.isNotBlank() && draft.command.isNotBlank())
        }
    }
    val categories = library.categories.sortedBy { library.categoryPath(it.id) }
    NyaTermSingleChoiceDialog(chooseCategory, stringResource(R.string.qc_categories), listOf(stringResource(R.string.qc_uncategorized)) + categories.map { library.categoryPath(it.id) },
        categories.indexOfFirst { it.id == draft.categoryId } + 1,
        onSelected = { draft = draft.edit("category_id" to (categories.getOrNull(it - 1)?.id?.let(::JsonPrimitive) ?: JsonNull)); chooseCategory = false },
        onDismiss = { chooseCategory = false }, dismissLabel = stringResource(R.string.close), useWindowDialog = true)
    NyaTermSingleChoiceDialog(chooseMode, stringResource(R.string.qc_mode), listOf(stringResource(R.string.qc_append), stringResource(R.string.qc_execute)), if (draft.executionMode == "append") 0 else 1,
        onSelected = { draft = draft.edit("execution_mode" to JsonPrimitive(if (it == 0) "append" else "execute")); chooseMode = false },
        onDismiss = { chooseMode = false }, dismissLabel = stringResource(R.string.close), useWindowDialog = true)
    NyaTermDialog(delete, stringResource(R.string.qc_delete), stringResource(R.string.qc_delete), stringResource(R.string.close),
        onConfirm = { action { workspace.deleteQuickCommand(initial.id) } }, onDismiss = { if (!busy) delete = false }, confirmEnabled = !busy, useWindowDialog = true) {
        NyaTermText(stringResource(R.string.qc_delete_hint))
        if (failed) NyaTermText(stringResource(R.string.qc_save_error), tone = NyaTermTextTone.ERROR)
    }
    NyaTermDialog(discard, stringResource(R.string.qc_discard), stringResource(R.string.close), stringResource(R.string.qc_edit),
        onConfirm = onClose, onDismiss = { discard = false }, useWindowDialog = true) {}
}

@Composable
internal fun QuickCommandPreview(command: QuickCommand, target: String, connected: Boolean, onSend: (ByteArray) -> Boolean, onClose: () -> Unit, onSent: () -> Unit) {
    val variables = remember(command) { QuickCommandTemplate.variables(command) }
    val values = remember(command) { mutableStateMapOf<String, String>().apply { variables.forEach { put(it.name, it.default) } } }
    val issue = remember(command) { QuickCommandTemplate.issue(command) }
    var text by remember { mutableStateOf(runCatching { QuickCommandTemplate.expand(command, values) }.getOrDefault(command.command)) }
    var valueError by remember { mutableStateOf(false) }
    var sendFailed by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun update(name: String, value: String) {
        values[name] = value
        val expanded = runCatching { QuickCommandTemplate.expand(command, values) }
        valueError = expanded.isFailure
        expanded.getOrNull()?.let { text = it }
    }
    QuickCommandFullScreen(command.label, onClose) {
        NyaTermText(stringResource(R.string.qc_target, target), role = NyaTermTextRole.BODY_SMALL)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (variables.isNotEmpty()) NyaTermText(stringResource(R.string.qc_parameter_hint), role = NyaTermTextRole.CAPTION)
            variables.distinctBy { it.name }.forEach { variable ->
                NyaTermTextField(values[variable.name].orEmpty(), { update(variable.name, it) }, variable.name, Modifier.fillMaxWidth())
                if (variable.options.isNotEmpty()) {
                    var options by remember { mutableStateOf(false) }
                    NyaTermTextButton(variable.options.joinToString(" / ").take(100), { options = true })
                    NyaTermSingleChoiceDialog(options, variable.name, variable.options, variable.options.indexOf(values[variable.name]),
                        onSelected = { update(variable.name, variable.options[it]); options = false }, onDismiss = { options = false },
                        dismissLabel = stringResource(R.string.close), useWindowDialog = true)
                }
            }
            NyaTermTextField(text, { text = it }, stringResource(R.string.qc_final_text), Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp), singleLine = false)
            if ('\n' in text || '\r' in text) NyaTermText(stringResource(R.string.qc_newline_hint), tone = NyaTermTextTone.ERROR)
            NyaTermText(stringResource(R.string.qc_controls), role = NyaTermTextRole.CAPTION)
            NyaTermText(QuickCommandTemplate.visibleControls(if (text.isEmpty()) "" else QuickCommandTemplate.payload(text, command.executionMode == "execute").toString(Charsets.UTF_8)), role = NyaTermTextRole.BODY_SMALL)
            issue?.let { NyaTermText(quickCommandIssueText(it), tone = NyaTermTextTone.ERROR) }
            if (valueError) NyaTermText(stringResource(R.string.qc_issue_template), tone = NyaTermTextTone.ERROR)
        }
        if (!connected || sendFailed) NyaTermText(stringResource(R.string.qc_disconnected), tone = NyaTermTextTone.ERROR)
        NyaTermPrimaryButton(stringResource(if (command.executionMode == "append") R.string.qc_append else R.string.qc_execute), {
            if (!sent) {
                val success = onSend(QuickCommandTemplate.payload(text, command.executionMode == "execute"))
                sendFailed = !success
                if (success) { sent = true; Toast.makeText(context, R.string.qc_sent, Toast.LENGTH_SHORT).show(); onSent() }
            }
        }, Modifier.fillMaxWidth().padding(bottom = 8.dp), enabled = connected && !sent && issue == null && !valueError && text.isNotEmpty())
    }
}
