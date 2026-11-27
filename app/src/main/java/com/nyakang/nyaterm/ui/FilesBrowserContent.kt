package com.nyakang.nyaterm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FilesHostPicker(
    hosts: List<HostProfile>,
    sessions: List<TerminalSessionSnapshot>,
    errorMessage: String?,
    padding: PaddingValues,
    onConnect: (HostProfile) -> Unit,
    onConnectSession: (String) -> Unit,
) {
    val activeSessions = sessions.filter {
        it.status == TerminalSessionStatus.STARTING || it.status == TerminalSessionStatus.RUNNING
    }
    if (hosts.isEmpty() && activeSessions.isEmpty()) {
        NyaTermPageEmptyState(
            title = stringResource(R.string.files_no_hosts_title),
            summary = stringResource(R.string.files_no_hosts_summary),
            icon = Icons.Outlined.Folder,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = padding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = padding.calculateBottomPadding(),
                ),
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 12.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "intro") {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NyaTermText(
                    text = stringResource(R.string.files_choose_host),
                    role = NyaTermTextRole.SECTION,
                )
                NyaTermText(
                    text = stringResource(R.string.files_choose_host_summary),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
        }
        errorMessage?.let { message ->
            item(key = "error") {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NyaTermText(
                            text = stringResource(R.string.files_connect_failed),
                            role = NyaTermTextRole.SECTION,
                            tone = NyaTermTextTone.ERROR,
                        )
                        NyaTermText(
                            text = message,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                        )
                    }
                }
            }
        }
        if (activeSessions.isNotEmpty()) {
            item(key = "sessions-title") {
                NyaTermText(
                    text = stringResource(R.string.files_active_sessions),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    role = NyaTermTextRole.SECTION,
                )
            }
            items(activeSessions, key = { "session-${it.id}" }) { session ->
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermListItem(
                        title = session.launchSpec.destination,
                        summary = buildString {
                            session.currentRemoteDirectory?.let {
                                append(it)
                                append(" · ")
                            }
                            append(sessionStatusText(session))
                        },
                        icon = Icons.Outlined.Terminal,
                        onClick = { onConnectSession(session.id) },
                    )
                }
            }
        }
        if (hosts.isNotEmpty()) {
            item(key = "hosts-title") {
                NyaTermText(
                    text = stringResource(R.string.files_saved_hosts),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    role = NyaTermTextRole.SECTION,
                )
            }
        }
        items(hosts, key = { it.id }) { host ->
            NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                NyaTermListItem(
                    title = host.name,
                    summary = buildString {
                        if (host.username.isNotBlank()) append(host.username).append('@')
                        append(host.hostname).append(':').append(host.port)
                    },
                    leadingContent = {
                        HostIcon(
                            iconKey = host.icon,
                            modifier = Modifier.size(30.dp),
                        )
                    },
                    onClick = { onConnect(host) },
                )
            }
        }
    }
}

@Composable
internal fun FilesConnectingState(
    host: HostProfile?,
    padding: PaddingValues,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                top = padding.calculateTopPadding(),
                end = 24.dp,
                bottom = padding.calculateBottomPadding(),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.height(18.dp))
        NyaTermText(
            text = stringResource(R.string.files_connecting, host?.name.orEmpty()),
            role = NyaTermTextRole.SECTION,
        )
        Spacer(modifier = Modifier.height(6.dp))
        NyaTermText(
            text = stringResource(R.string.files_connecting_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        Spacer(modifier = Modifier.height(18.dp))
        NyaTermTextButton(
            text = stringResource(R.string.close),
            onClick = onCancel,
        )
    }
}

@Composable
internal fun FilesPathBar(
    path: String,
    canNavigateUp: Boolean,
    onNavigateUp: () -> Unit,
    onNavigatePath: (String) -> Unit,
) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var input by remember(path) { mutableStateOf(TextFieldValue(path)) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun finishEditing(navigate: Boolean) {
        val target = input.text.trim()
        if (navigate && target.isNotEmpty()) {
            onNavigatePath(target)
        }
        isEditing = false
        keyboardController?.hide()
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            input = TextFieldValue(
                text = path,
                selection = TextRange(0, path.length),
            )
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    BackHandler(enabled = isEditing) {
        finishEditing(navigate = false)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesHeaderButton(
            icon = Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(R.string.files_up),
            enabled = canNavigateUp,
            onClick = onNavigateUp,
        )
        if (isEditing) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = nyaTermTextColor(NyaTermTextTone.PRIMARY),
                ),
                cursorBrush = SolidColor(nyaTermTextColor(NyaTermTextTone.ACCENT)),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = { finishEditing(navigate = true) },
                    onDone = { finishEditing(navigate = true) },
                ),
            )
        } else {
            NyaTermText(
                text = path,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .clickable { isEditing = true },
                role = NyaTermTextRole.BODY_SMALL,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun FilesDirectoryContent(
    entries: List<RemoteFileEntry>,
    filtered: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    isLoading: Boolean,
    errorMessage: String?,
    padding: PaddingValues,
    onEntryClick: (RemoteFileEntry) -> Unit,
    onEntryLongClick: (RemoteFileEntry) -> Unit,
    onDismissError: () -> Unit,
    onEntryActions: (RemoteFileEntry) -> Unit = onEntryLongClick,
) {
    if (entries.isEmpty() && !isLoading && errorMessage == null) {
        NyaTermPageEmptyState(
            title = stringResource(if (filtered) R.string.hosts_no_matches_title else R.string.files_folder_empty_title),
            summary = stringResource(if (filtered) R.string.files_filter_empty else R.string.files_folder_empty_summary),
            icon = Icons.Outlined.Folder,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = padding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = padding.calculateBottomPadding(),
                ),
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            top = padding.calculateTopPadding() + 8.dp,
            end = 12.dp,
            bottom = padding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        errorMessage?.let { message ->
            item(key = "error") {
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            NyaTermText(
                                text = stringResource(R.string.files_operation_failed),
                                role = NyaTermTextRole.SECTION,
                                tone = NyaTermTextTone.ERROR,
                            )
                            NyaTermText(
                                text = message,
                                role = NyaTermTextRole.BODY_SMALL,
                                tone = NyaTermTextTone.SECONDARY,
                            )
                        }
                        FilesHeaderButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close),
                            onClick = onDismissError,
                        )
                    }
                }
            }
        }

        if (isLoading) {
            item(key = "loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        }

        items(
            items = entries,
            key = { it.path.value },
            contentType = { if (it.isDirectory) "directory" else "file" },
        ) { entry ->
            val summary = remember(
                entry.isDirectory,
                entry.sizeBytes,
                entry.modifiedTimeSeconds,
            ) {
                fileSummary(entry)
            }
            NyaTermListItem(
                modifier = Modifier.semantics { selected = entry.path.value in selectedPaths },
                trailingContent = { FilesHeaderButton(Icons.Outlined.MoreVert, stringResource(R.string.hosts_more_actions), onClick = { onEntryActions(entry) }) },
                title = (if (entry.path.value in selectedPaths) "✓ " else "") + entry.name,
                summary = summary,
                leadingContent = {
                    NyaTermIcon(
                        imageVector = remoteFileIcon(entry),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = remoteFileIconTint(entry),
                    )
                },
                onClick = { onEntryClick(entry) },
                onLongClick = { onEntryLongClick(entry) },
            )
        }
    }
}

@Composable
internal fun FilesHeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(23.dp),
            tone = if (enabled) NyaTermTextTone.PRIMARY else NyaTermTextTone.SECONDARY,
        )
    }
}

internal fun fileSummary(entry: RemoteFileEntry): String {
    val modified = runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(entry.modifiedTimeSeconds * 1000L))
    }.getOrDefault("")
    return if (entry.isDirectory) {
        modified
    } else {
        listOf(formatBytes(entry.sizeBytes), modified)
            .filter(String::isNotBlank)
            .joinToString(" · ")
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex++
    }
    return if (value >= 10 || value % 1.0 == 0.0) {
        "%.0f %s".format(value, units[unitIndex])
    } else {
        "%.1f %s".format(value, units[unitIndex])
    }
}

internal fun permissionString(permissions: Int): String =
    (permissions and 0x1FF).toString(8).padStart(3, '0')

private fun remoteFileIcon(entry: RemoteFileEntry): ImageVector {
    if (entry.isSymbolicLink) return Icons.Outlined.Link
    if (entry.isDirectory) return Icons.Outlined.Folder

    val baseName = entry.name.lowercase()
    val extension = baseName
        .takeIf { it.lastIndexOf('.') > 0 }
        ?.substringAfterLast('.')
        .orEmpty()

    if (baseName in shellFileNames) return Icons.Outlined.Terminal

    return when (extension) {
        "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "less",
        "py", "pyc", "php", "rs", "go", "c", "h", "cpp", "hpp", "cc",
        "java", "kt", "kts", "swift", "dart",
        -> Icons.Outlined.Code

        "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1" -> Icons.Outlined.Terminal

        "json", "jsonc", "yaml", "yml", "toml", "xml" -> Icons.Outlined.DataObject
        "ini", "env", "conf", "config", "properties" -> Icons.Outlined.Settings
        "sql", "db", "sqlite", "sqlite3" -> Icons.Outlined.Storage
        "md", "mdx", "txt", "rtf", "log" -> Icons.AutoMirrored.Outlined.Article
        "doc", "docx", "odt" -> Icons.Outlined.Description
        "pdf" -> Icons.Outlined.PictureAsPdf
        "xls", "xlsx", "ods", "csv", "tsv" -> Icons.Outlined.TableChart
        "ppt", "pptx", "odp" -> Icons.Outlined.CoPresent

        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "heic", "heif" ->
            Icons.Outlined.Image

        "mp4", "mkv", "avi", "mov", "webm", "m4v" -> Icons.Outlined.Movie
        "mp3", "wav", "ogg", "flac", "m4a", "aac" -> Icons.Outlined.AudioFile
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst" -> Icons.Outlined.FolderZip
        "exe", "apk", "aab", "dmg", "iso", "appimage" -> Icons.Outlined.Apps
        "lock" -> Icons.Outlined.Lock

        else -> if (baseName.startsWith('.')) {
            Icons.Outlined.Settings
        } else {
            Icons.AutoMirrored.Outlined.InsertDriveFile
        }
    }
}

@Composable
private fun remoteFileIconTint(entry: RemoteFileEntry): Color {
    val primary = nyaTermTextColor(NyaTermTextTone.PRIMARY)
    val secondary = nyaTermTextColor(NyaTermTextTone.SECONDARY)
    val darkTheme = primary.luminance() > 0.5f

    fun semantic(light: Long, dark: Long): Color =
        Color(if (darkTheme) dark else light)

    if (entry.isSymbolicLink) {
        return semantic(
            light = 0xFF0087A8,
            dark = 0xFF67E8F9,
        )
    }
    if (entry.isDirectory) return nyaTermTextColor(NyaTermTextTone.ACCENT)

    val baseName = entry.name.lowercase()
    val extension = baseName
        .takeIf { it.lastIndexOf('.') > 0 }
        ?.substringAfterLast('.')
        .orEmpty()

    if (baseName in shellFileNames) {
        return semantic(0xFF15803D, 0xFF4ADE80)
    }

    return when (extension) {
        "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "less",
        "py", "pyc", "php", "rs", "go", "c", "h", "cpp", "hpp", "cc",
        "java", "kt", "kts", "swift", "dart",
        -> semantic(0xFF2563EB, 0xFF60A5FA)

        "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1" ->
            semantic(0xFF15803D, 0xFF4ADE80)

        "json", "jsonc", "yaml", "yml", "toml", "xml" ->
            semantic(0xFF7C3AED, 0xFFA78BFA)

        "ini", "env", "conf", "config", "properties" -> secondary
        "sql", "db", "sqlite", "sqlite3" ->
            semantic(0xFF64748B, 0xFF94A3B8)

        "md", "mdx", "txt", "rtf", "log" -> primary
        "doc", "docx", "odt" ->
            semantic(0xFF2563EB, 0xFF60A5FA)
        "pdf" ->
            semantic(0xFFDC2626, 0xFFF87171)
        "xls", "xlsx", "ods", "csv", "tsv" ->
            semantic(0xFF15803D, 0xFF4ADE80)
        "ppt", "pptx", "odp" ->
            semantic(0xFFC2410C, 0xFFFB923C)

        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "heic", "heif" ->
            semantic(0xFFDB2777, 0xFFF472B6)

        "mp4", "mkv", "avi", "mov", "webm", "m4v" ->
            semantic(0xFF7C3AED, 0xFFA78BFA)
        "mp3", "wav", "ogg", "flac", "m4a", "aac" ->
            semantic(0xFFB45309, 0xFFFBBF24)
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst" ->
            semantic(0xFFB45309, 0xFFFBBF24)
        "exe", "apk", "aab", "dmg", "iso", "appimage" ->
            semantic(0xFF0F766E, 0xFF2DD4BF)

        "lock" -> secondary
        else -> if (baseName.startsWith('.')) secondary else primary
    }
}

private val shellFileNames = setOf(
    ".bashrc",
    ".bash_profile",
    ".profile",
    ".zshrc",
    ".zprofile",
    ".zlogin",
    ".zlogout",
)
