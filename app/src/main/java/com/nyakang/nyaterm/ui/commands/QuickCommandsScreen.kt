package com.nyakang.nyaterm.ui.commands

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermDropdownMenu
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermIconButton
import com.nyakang.nyaterm.ui.components.NyaTermInlineEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSearchField
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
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
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .padding(padding).consumeWindowInsets(padding).imePadding()
    ) {
        NyaTermPageHeader(stringResource(R.string.qc_title), onBack = onBack) {
            NyaTermIconButton(onClick = { editing = QuickCommand.create() }, embedded = true) {
                NyaTermIcon(Icons.Outlined.Add, stringResource(R.string.qc_new))
            }
            QuickCommandsOverflowMenu(
                onImport = { picker.launch(arrayOf("*/*")) },
                onManageCategories = { categories = true },
            )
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
private fun QuickCommandsOverflowMenu(onImport: () -> Unit, onManageCategories: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        NyaTermIconButton(onClick = { expanded = true }, embedded = true) {
            NyaTermIcon(Icons.Outlined.MoreVert, stringResource(R.string.qc_more_actions), Modifier.size(25.dp))
        }
        NyaTermDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(220.dp),
        ) {
            NyaTermListItem(stringResource(R.string.qc_import), icon = Icons.Outlined.FileOpen,
                onClick = { expanded = false; onImport() })
            NyaTermListItem(stringResource(R.string.qc_manage_categories), icon = Icons.Outlined.Category,
                onClick = { expanded = false; onManageCategories() })
        }
    }
}

@Composable
internal fun QuickCommandList(
    library: QuickCommandLibrary,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 16.dp,
    opacity: Float = 1f,
    compact: Boolean = false,
    onSelect: (QuickCommand) -> Unit,
) {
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
    val emptyMessage = if (library.commands.isEmpty()) R.string.qc_empty else R.string.qc_no_matches
    Column(modifier) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            NyaTermSearchField(query, { query = it }, stringResource(R.string.qc_search_compact), Modifier.fillMaxWidth().padding(horizontal = 16.dp), height = 48.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                QuickCommandFilter(
                    if (uncategorized) stringResource(R.string.qc_uncategorized) else filter?.let(library::categoryPath) ?: stringResource(R.string.qc_all),
                    Modifier.weight(1f), onClick = { chooseCategory = true })
                QuickCommandFilter(stringResource(if (recent) R.string.qc_recent else R.string.qc_pinned_first),
                    Modifier.weight(1f), onClick = { recent = !recent }, sort = true)
            }
        }
        if (compact) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .heightIn(max = 42.dp * 12)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = opacity))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (commands.isEmpty()) {
                    NyaTermText(stringResource(emptyMessage), Modifier.padding(16.dp))
                } else {
                    commands.forEach { command ->
                        QuickCommandCompactButton(command) { onSelect(command) }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (commands.isEmpty()) item {
                    NyaTermInlineEmptyState(
                        title = stringResource(R.string.qc_title),
                        summary = stringResource(emptyMessage),
                        icon = Icons.Outlined.Terminal,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(commands, key = { it.id }) { command ->
                    QuickCommandRow(command, library.categoryPath(command.categoryId), opacity) { onSelect(command) }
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
    onManage: () -> Unit, onClose: () -> Unit, opacity: Float = 1f,
) {
    var selected by remember(controller) { mutableStateOf<QuickCommand?>(null) }
    var sent by remember(controller) { mutableStateOf(false) }
    var failed by remember(controller) { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(controller) { keyboard?.hide() }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        dragHandle = {
            Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.8f)) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        NyaTermText(stringResource(R.string.qc_title), Modifier.weight(1f), role = NyaTermTextRole.TITLE)
                        NyaTermTextButton(stringResource(R.string.qc_manage), { onClose(); onManage() })
                    }
                }
                if (failed) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        NyaTermText(stringResource(R.string.qc_disconnected), tone = NyaTermTextTone.ERROR,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                }
                QuickCommandList(library, Modifier.weight(1f), opacity = opacity, compact = true) { command ->
                    val bytes = QuickCommandTemplate.directPayload(command)
                    if (bytes == null) {
                        selected = command
                    } else if (!sent) {
                        sent = connected && controller.sendQuickCommand(sessionId, bytes)
                        failed = !sent
                        if (sent) {
                            workspace.recordQuickCommandUse(command.id)
                            onClose()
                        }
                    }
                }
            }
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

@Composable
private fun QuickCommandFilter(label: String, modifier: Modifier, onClick: () -> Unit, sort: Boolean = false) {
    Row(modifier.clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (sort) NyaTermIcon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(18.dp), tone = NyaTermTextTone.SECONDARY)
        NyaTermText(label, Modifier.weight(1f), role = NyaTermTextRole.BODY_SMALL, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!sort) NyaTermIcon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tone = NyaTermTextTone.SECONDARY)
    }
}

@Composable
private fun CommandCard(opacity: Float, content: @Composable ColumnScope.() -> Unit) {
    if (opacity == 1f) NyaTermCard(Modifier.fillMaxWidth(), content = content)
    else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = opacity)), content = content)
}

@Composable
private fun QuickCommandCompactButton(command: QuickCommand, onClick: () -> Unit) {
    val unavailable = QuickCommandTemplate.issue(command) != null
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (unavailable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NyaTermText(command.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (command.pinned) {
                NyaTermIcon(Icons.Outlined.PushPin, stringResource(R.string.qc_pin), Modifier.size(16.dp),
                    tone = NyaTermTextTone.SECONDARY)
            }
        }
    }
}

@Composable
private fun QuickCommandRow(command: QuickCommand, category: String, opacity: Float, onClick: () -> Unit) {
    val unavailable = QuickCommandTemplate.issue(command) != null
    CommandCard(opacity) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NyaTermText(command.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        tone = if (unavailable) NyaTermTextTone.ERROR else NyaTermTextTone.PRIMARY)
                    if (command.pinned) NyaTermIcon(Icons.Outlined.PushPin, stringResource(R.string.qc_pin), Modifier.size(16.dp), tone = NyaTermTextTone.SECONDARY)
                }
                if (command.description.isNotBlank()) NyaTermText(command.description.replace('\n', ' '),
                    role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                val metadata = listOfNotNull(category.takeIf { it.isNotBlank() },
                    if (unavailable) stringResource(R.string.qc_unavailable) else null).joinToString(" · ")
                if (metadata.isNotEmpty()) NyaTermText(metadata, role = NyaTermTextRole.CAPTION,
                    tone = if (unavailable) NyaTermTextTone.ERROR else NyaTermTextTone.SECONDARY, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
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
