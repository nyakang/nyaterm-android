package com.nyakang.nyaterm.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.core.terminal.TerminalSession
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

@Composable
internal fun QuickCommandsScreen(padding: PaddingValues, library: QuickCommandLibrary, workspace: NyaTermWorkspaceViewModel, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<QuickCommand?>(null) }
    var categories by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importing = it }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).consumeWindowInsets(padding).imePadding()) {
        NyaTermPageHeader(stringResource(R.string.qc_title), onBack = onBack)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            NyaTermTextButton(stringResource(R.string.qc_new), { editing = QuickCommand.create() })
            NyaTermTextButton(stringResource(R.string.qc_import), { picker.launch(arrayOf("*/*")) })
            NyaTermTextButton(stringResource(R.string.qc_categories), { categories = true })
        }
        QuickCommandList(library, Modifier.weight(1f)) { editing = it }
    }
    editing?.let { command ->
        key(command.id) {
            QuickCommandEditor(command, library, workspace, onClose = { editing = null }, onDuplicate = {
                editing = command.edit("id" to JsonPrimitive(UUID.randomUUID().toString()),
                    "created_at" to JsonPrimitive(System.currentTimeMillis()), "use_count" to JsonPrimitive(0)).copy(lastUsedAt = 0)
            })
        }
    }
    if (categories) QuickCommandCategories(library, workspace) { categories = false }
    importing?.let { uri -> QuickCommandImport(uri, library, workspace) { importing = null } }
}

@Composable
internal fun QuickCommandList(library: QuickCommandLibrary, modifier: Modifier = Modifier, onSelect: (QuickCommand) -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(null) }
    var uncategorized by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(false) }
    var chooseCategory by remember { mutableStateOf(false) }
    val categories = library.categories.sortedWith(compareBy({ it.sortOrder }, { library.categoryPath(it.id) }))
    val commands = remember(library, query, filter, uncategorized, recent) {
        library.commands.filter { command ->
            (if (uncategorized) command.categoryId == null else filter?.let { library.isInCategory(command, it) } ?: true) &&
                listOf(command.label, command.description, command.command).any { it.contains(query, ignoreCase = true) }
        }.sortedWith(if (recent) compareByDescending<QuickCommand> { it.lastUsedAt }.thenBy { it.sortOrder }
            else compareByDescending<QuickCommand> { it.pinned }.thenBy { it.sortOrder }.thenBy { it.label })
    }
    Column(modifier) {
        NyaTermSearchField(query, { query = it }, stringResource(R.string.qc_search), Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            NyaTermTextButton(if (uncategorized) stringResource(R.string.qc_uncategorized) else filter?.let(library::categoryPath) ?: stringResource(R.string.qc_all), { chooseCategory = true }, Modifier.weight(1f))
            NyaTermTextButton(stringResource(if (recent) R.string.qc_recent else R.string.qc_pinned_first), { recent = !recent })
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (commands.isEmpty()) item { NyaTermText(stringResource(R.string.qc_empty), Modifier.padding(16.dp)) }
            items(commands, key = { it.id }) { command ->
                val badges = buildList {
                    add(stringResource(if (command.executionMode == "append") R.string.qc_append else R.string.qc_execute))
                    if ('\n' in command.command || '\r' in command.command) add(stringResource(R.string.qc_multiline))
                    if (QuickCommandTemplate.variables(command).isNotEmpty()) add(stringResource(R.string.qc_parameters))
                    if (QuickCommandTemplate.issue(command) != null) add(stringResource(R.string.qc_unavailable))
                }
                NyaTermCard(Modifier.fillMaxWidth()) {
                    NyaTermListItem(
                        title = (if (command.pinned) "★ " else "") + command.label,
                        summary = listOf(command.description.take(100), library.categoryPath(command.categoryId), badges.joinToString(" · ")).filter(String::isNotEmpty).joinToString("\n"),
                        leadingContent = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val tag = (command.fields["icon_tag"] as? JsonPrimitive)?.contentOrNull
                                NyaTermIcon(when (tag) {
                                    "code", "script" -> Icons.Outlined.Code
                                    "server", "host" -> Icons.Outlined.Dns
                                    "database", "storage" -> Icons.Outlined.Storage
                                    "folder" -> Icons.Outlined.Folder
                                    else -> Icons.Outlined.Terminal
                                }, contentDescription = null)
                                quickCommandColor(command)?.let { Box(Modifier.size(6.dp).background(it, CircleShape)) }
                            }
                        },
                        onClick = { onSelect(command) },
                    )
                }
            }
        }
    }
    NyaTermSingleChoiceDialog(chooseCategory, stringResource(R.string.qc_categories),
        listOf(stringResource(R.string.qc_all), stringResource(R.string.qc_uncategorized)) + categories.map { library.categoryPath(it.id) },
        if (uncategorized) 1 else if (filter == null) 0 else categories.indexOfFirst { it.id == filter } + 2,
        onSelected = { uncategorized = it == 1; filter = categories.getOrNull(it - 2)?.id; chooseCategory = false },
        onDismiss = { chooseCategory = false }, dismissLabel = stringResource(R.string.close), useWindowDialog = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickCommandsSheet(
    library: QuickCommandLibrary, workspace: NyaTermWorkspaceViewModel,
    controller: TerminalSession, sessionId: String, target: String, connected: Boolean,
    onManage: () -> Unit, onClose: () -> Unit,
) {
    var selected by remember(controller) { mutableStateOf<QuickCommand?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(controller) { keyboard?.hide() }
    // Sheet chrome is shared; all content uses the selected Miuix/Material component adapters.
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surface, contentWindowInsets = { WindowInsets.systemBars }) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                NyaTermText(stringResource(R.string.qc_title), role = NyaTermTextRole.TITLE)
                NyaTermTextButton(stringResource(R.string.qc_manage), { onClose(); onManage() })
            }
            NyaTermText(stringResource(R.string.qc_target, target), Modifier.padding(horizontal = 16.dp), role = NyaTermTextRole.CAPTION)
            QuickCommandList(library, Modifier.weight(1f)) { selected = it }
        }
    }
    selected?.let { command ->
        key(command.id, controller) {
            QuickCommandPreview(command, target, connected,
                onSend = { bytes -> controller.sendQuickCommand(sessionId, bytes).also { if (it) workspace.recordQuickCommandUse(command.id) } },
                onClose = { selected = null }, onSent = onClose)
        }
    }
}

private fun quickCommandColor(command: QuickCommand): Color? {
    val tag = (command.fields["color_tag"] as? JsonPrimitive)?.contentOrNull ?: return null
    return when (tag.lowercase()) {
        "blue" -> Color(0xFF448AFF)
        "green" -> Color(0xFF43A047)
        "red" -> Color(0xFFEF5350)
        "yellow", "amber" -> Color(0xFFFFB300)
        "orange" -> Color(0xFFFF8A65)
        "purple" -> Color(0xFFAB47BC)
        "cyan" -> Color(0xFF26C6DA)
        else -> if (tag.matches(Regex("#[0-9a-fA-F]{6}"))) Color(0xFF000000L or tag.drop(1).toLong(16)) else null
    }
}

@Composable
private fun QuickCommandCategories(library: QuickCommandLibrary, workspace: NyaTermWorkspaceViewModel, onClose: () -> Unit) {
    var editing by remember { mutableStateOf<QuickCommandCategory?>(null) }
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<QuickCommandCategory?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun action(block: suspend () -> Unit) {
        scope.launch {
            busy = true; failed = false
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    QuickCommandFullScreen(stringResource(R.string.qc_categories), { if (!busy) onClose() }) {
        NyaTermTextField(name, { name = it }, stringResource(R.string.qc_name), Modifier.fillMaxWidth(), enabled = !busy)
        NyaTermPrimaryButton(stringResource(if (editing == null) R.string.qc_new else R.string.save), {
            val item = editing ?: QuickCommandCategory(buildJsonObject { put("id", UUID.randomUUID().toString()) })
            action { workspace.saveCommandCategory(item.edit("name" to JsonPrimitive(name.trim()))); name = ""; editing = null }
        }, enabled = !busy && name.isNotBlank())
        if (failed) NyaTermText(stringResource(R.string.qc_save_error), tone = NyaTermTextTone.ERROR)
        LazyColumn(Modifier.weight(1f)) {
            items(library.categories, key = { it.id }) { category ->
                NyaTermListItem(library.categoryPath(category.id), onClick = { editing = category; name = category.name }, enabled = !busy,
                    trailingContent = { NyaTermTextButton(stringResource(R.string.qc_delete), { deleting = category }, enabled = !busy) })
            }
        }
    }
    NyaTermDialog(deleting != null, stringResource(R.string.qc_delete), stringResource(R.string.qc_delete), stringResource(R.string.close),
        onConfirm = { val id = deleting!!.id; action { workspace.deleteCommandCategory(id); deleting = null; if (editing?.id == id) { editing = null; name = "" } } },
        onDismiss = { if (!busy) deleting = null }, confirmEnabled = !busy, useWindowDialog = true) {
        NyaTermText(stringResource(R.string.qc_category_delete))
        if (failed) NyaTermText(stringResource(R.string.qc_save_error), tone = NyaTermTextTone.ERROR)
    }
}
