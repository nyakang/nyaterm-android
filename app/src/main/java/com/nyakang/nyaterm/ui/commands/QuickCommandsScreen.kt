package com.nyakang.nyaterm.ui.commands

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.*
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermDropdownMenu
import com.nyakang.nyaterm.ui.components.NyaTermIcon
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
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).consumeWindowInsets(padding).imePadding()) {
        Column(Modifier.fillMaxSize()) {
            NyaTermPageHeader(stringResource(R.string.qc_title), onBack = onBack, actions = {
                QuickCommandsOverflowMenu(
                    onImport = { picker.launch(arrayOf("*/*")) },
                    onManageCategories = { categories = true },
                )
            })
            QuickCommandList(library, Modifier.weight(1f), bottomContentPadding = 94.dp) { editing = it }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp)
                .size(58.dp).shadow(8.dp, CircleShape).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(role = Role.Button) { editing = QuickCommand.create() },
            contentAlignment = Alignment.Center,
        ) {
            NyaTermIcon(Icons.Outlined.Add, stringResource(R.string.qc_new), Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimary)
        }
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
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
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
    Column(modifier) {
        NyaTermSearchField(query, { query = it }, stringResource(R.string.qc_search_compact), Modifier.fillMaxWidth().padding(horizontal = 16.dp), height = 48.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            QuickCommandFilter(
                if (uncategorized) stringResource(R.string.qc_uncategorized) else filter?.let(library::categoryPath) ?: stringResource(R.string.qc_all),
                Modifier.weight(1f), onClick = { chooseCategory = true })
            QuickCommandFilter(stringResource(if (recent) R.string.qc_recent else R.string.qc_pinned_first),
                Modifier.weight(1f), onClick = { recent = !recent }, sort = true)
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (commands.isEmpty()) item { NyaTermText(stringResource(R.string.qc_empty), Modifier.padding(16.dp)) }
            items(commands, key = { it.id }) { command ->
                QuickCommandRow(command, library.categoryPath(command.categoryId), opacity) { onSelect(command) }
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
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = opacity),
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f * opacity),
        dragHandle = {
            Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
        },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                NyaTermText(stringResource(R.string.qc_title), Modifier.weight(1f), role = NyaTermTextRole.TITLE)
                TextButton(onClick = { onClose(); onManage() }) { NyaTermText(stringResource(R.string.qc_manage), tone = NyaTermTextTone.ACCENT) }
            }
            NyaTermText(target, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                role = NyaTermTextRole.CAPTION, tone = NyaTermTextTone.SECONDARY, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (failed) NyaTermText(stringResource(R.string.qc_disconnected), tone = NyaTermTextTone.ERROR)
            QuickCommandList(library, Modifier.weight(1f), opacity = opacity) { command ->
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
        .clickable(onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (sort) NyaTermIcon(Icons.Outlined.Sort, null, Modifier.size(18.dp), tone = NyaTermTextTone.SECONDARY)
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
private fun QuickCommandRow(command: QuickCommand, category: String, opacity: Float, onClick: () -> Unit) {
    val tag = (command.fields["icon_tag"] as? JsonPrimitive)?.contentOrNull
    val unavailable = QuickCommandTemplate.issue(command) != null
    val primaryText = com.nyakang.nyaterm.ui.components.nyaTermTextColor(NyaTermTextTone.PRIMARY)
    val outline = if (primaryText.luminance() > 0.5f) Color.Black else Color.White
    val readableStyle = if (opacity <= 0f) {
        TextStyle(shadow = Shadow(outline.copy(alpha = 0.95f), Offset.Zero, 3f))
    } else null
    CommandCard(opacity) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                NyaTermIcon(when (tag) {
                    "code", "script" -> Icons.Outlined.Code
                    "server", "host" -> Icons.Outlined.Dns
                    "database", "storage" -> Icons.Outlined.Storage
                    "folder" -> Icons.Outlined.Folder
                    else -> Icons.Outlined.Terminal
                }, null, Modifier.size(24.dp))
                quickCommandColor(command)?.let { color ->
                    Box(Modifier.align(Alignment.BottomEnd).size(6.dp).background(color, CircleShape))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NyaTermText(command.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textStyle = readableStyle)
                    if (command.pinned) NyaTermIcon(Icons.Outlined.PushPin, stringResource(R.string.qc_pin), Modifier.size(16.dp), tone = NyaTermTextTone.SECONDARY)
                }
                if (command.description.isNotBlank()) NyaTermText(command.description.replace('\n', ' '),
                    role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textStyle = readableStyle)
                val metadata = listOfNotNull(category.takeIf { it.isNotBlank() },
                    if (unavailable) stringResource(R.string.qc_unavailable) else null).joinToString(" · ")
                if (metadata.isNotEmpty()) NyaTermText(metadata, role = NyaTermTextRole.CAPTION,
                    tone = if (unavailable) NyaTermTextTone.ERROR else NyaTermTextTone.SECONDARY, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textStyle = readableStyle)
            }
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
