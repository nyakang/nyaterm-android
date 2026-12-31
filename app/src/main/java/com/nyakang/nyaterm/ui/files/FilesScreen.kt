package com.nyakang.nyaterm.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.files.DirectorySort
import com.nyakang.nyaterm.core.files.FilesConnectionStatus
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.files.RemoteFilesWorkspace
import com.nyakang.nyaterm.core.files.RemotePath
import com.nyakang.nyaterm.core.files.filterDirectory
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermSearchField
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.hosts.HostConnectionDialog
import com.nyakang.nyaterm.ui.sessions.connectionLabel
import kotlinx.coroutines.launch

private enum class FilesCreateKind {
    FILE,
    DIRECTORY,
}

@Composable
internal fun RemoteFilesScreen(
    padding: PaddingValues,
    hosts: List<HostProfile>,
    sessions: List<TerminalSessionSnapshot>,
    filesWorkspace: RemoteFilesWorkspace,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onConnectSession: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenEditor: (String) -> Unit,
) {
    val state by filesWorkspace.state.collectAsStateWithLifecycle()
    val drafts by filesWorkspace.editor.drafts.collectAsStateWithLifecycle()
    var filter by remember(state.host?.id, state.connectedUsername, state.currentPath) {
        mutableStateOf<String?>(null)
    }
    val searching = filter != null
    var sort by rememberSaveable { mutableStateOf(DirectorySort.NAME) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var batchConnectionVersion by remember { mutableStateOf(0L) }
    var batchEntries by remember { mutableStateOf(emptyList<RemoteFileEntry>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    LaunchedEffect(state.host?.id, state.connectedUsername, state.currentPath) {
        selection = emptySet()
        confirmBatchDelete = false
    }
    LaunchedEffect(state.entries) {
        selection = selection.intersect(state.entries.map { it.path.value }.toSet())
    }
    val visibleEntries =
        remember(state.entries, filter, sort) { filterDirectory(state.entries, filter.orEmpty(), sort) }
    NyaTermDialog(
        confirmBatchDelete,
        stringResource(R.string.files_delete_title),
        stringResource(R.string.files_delete),
        stringResource(R.string.close),
        onConfirm = {
            filesWorkspace.deleteEntries(batchEntries, batchConnectionVersion)
            selection = emptySet()
            confirmBatchDelete = false
        },
        onDismiss = { confirmBatchDelete = false },
        confirmEnabled = !state.isOperationInProgress && selection.isNotEmpty(),
    ) {
        NyaTermText(stringResource(R.string.files_batch_delete_hint))
        NyaTermText(
            selection.joinToString("\n"),
            modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
        )
    }
    var showDrafts by rememberSaveable { mutableStateOf(false) }
    var showTransfers by rememberSaveable { mutableStateOf(false) }
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val linkedSession = sessions.firstOrNull { it.id == state.linkedSessionId }

    LaunchedEffect(linkedSession?.id, linkedSession?.currentRemoteDirectory) {
        val sessionId = linkedSession?.id ?: return@LaunchedEffect
        val directory = linkedSession.currentRemoteDirectory ?: return@LaunchedEffect
        filesWorkspace.syncLinkedSessionDirectory(sessionId, RemotePath(directory))
    }

    var pendingPasswordHost by remember { mutableStateOf<HostProfile?>(null) }
    var actionEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var createKind by rememberSaveable { mutableStateOf<FilesCreateKind?>(null) }
    var createName by rememberSaveable { mutableStateOf("") }
    var permissions by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var renameName by rememberSaveable { mutableStateOf("") }

    var actionVersion by remember { mutableStateOf(-1L) }
    var actionDirectory by remember { mutableStateOf<com.nyakang.nyaterm.core.files.RemotePath?>(null) }
    fun captureAction() {
        actionVersion = filesWorkspace.connectionVersion
        actionDirectory = filesWorkspace.state.value.currentPath
    }
    fun validAction(entry: RemoteFileEntry? = null) =
        filesWorkspace.validateAction(actionVersion, actionDirectory, entry)
    fun showActions(entry: RemoteFileEntry) {
        captureAction()
        actionEntry = entry
        renameName = entry.name
    }
    LaunchedEffect(state.status, filesWorkspace.connectionVersion, state.currentPath) {
        permissions = null
        actionEntry = null
        deleteEntry = null
        createKind = null
        confirmBatchDelete = false
    }

    val uploadLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            filesWorkspace.upload(uris)
            if (uris.isNotEmpty()) showTransfers = true
        }
    val downloadLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("*/*")
        ) { uri ->
            filesWorkspace.finishDownload(uri)
            if (uri != null) showTransfers = true
        }

    val directoryBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = directoryBackState,
        isBackEnabled =
            state.status == FilesConnectionStatus.CONNECTED &&
                (selection.isNotEmpty() || searching || state.backStack.isNotEmpty()),
        onBackCompleted = {
            when {
                selection.isNotEmpty() -> selection = emptySet()
                searching -> filter = null
                else -> filesWorkspace.navigateBack()
            }
        },
    )

    fun connectHost(host: HostProfile) {
        scope.launch {
            val identity =
                runCatching { onResolveHostIdentity(host) }
                    .onFailure {
                        Toast.makeText(
                                context,
                                it.message ?: resources.getString(R.string.files_connect_failed),
                                Toast.LENGTH_SHORT,
                            )
                            .show()
                    }
                    .getOrNull() ?: return@launch
            val password = identity.auth as? ResolvedSshAuth.Password
            if (password != null && password.secret == null) {
                pendingPasswordHost = host
            } else {
                filesWorkspace.connect(host, identity)
            }
        }
    }

    HostConnectionDialog(
        host = pendingPasswordHost,
        onDismiss = { pendingPasswordHost = null },
        onResolveHostIdentity = onResolveHostIdentity,
        onOpenHost = { host, identity ->
            filesWorkspace.connect(host, identity)
        },
    )

    state.hostKeyVerification?.let { record ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.host_key_verify_title),
            confirmLabel = stringResource(R.string.host_key_trust_connect),
            dismissLabel = stringResource(R.string.close),
            onConfirm = { filesWorkspace.respondHostKeyVerification(true) },
            onDismiss = { filesWorkspace.respondHostKeyVerification(false) },
        ) {
            NyaTermText(
                text = stringResource(R.string.host_key_verify_summary),
                tone = NyaTermTextTone.SECONDARY,
            )
            NyaTermText(text = record.hostIdentifier)
            NyaTermText(text = record.keyType, role = NyaTermTextRole.BODY_SMALL)
            NyaTermText(
                text = record.fingerprintSha256,
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
    }

    permissions?.let { PermissionDialog(filesWorkspace, it) { permissions = null } }
    FilesEntryActionDialog(
        onCopyPath = { path ->
            val clipboard = context.getSystemService(ClipboardManager::class.java)
                ?: return@FilesEntryActionDialog
            clipboard.setPrimaryClip(ClipData.newPlainText(resources.getString(R.string.files_copy_path), path))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.files_path_copied, Toast.LENGTH_SHORT).show()
            }
        },
        onPermissions = { entry ->
            if (validAction(entry)) permissions = entry
            actionEntry = null
        },
        entry = actionEntry,
        onDismiss = { actionEntry = null },
        renameName = renameName,
        onRenameNameChange = { renameName = it },
        renameEnabled = !state.isOperationInProgress,
        capabilities = state.capabilities,
        onRename = { entry, newName ->
            if (validAction(entry)) filesWorkspace.rename(entry, newName)
            actionEntry = null
            renameName = ""
        },
        onDelete = { entry ->
            actionEntry = null
            if (validAction(entry)) deleteEntry = entry
        },
        onEdit = { entry ->
            actionEntry = null
            if (entry.isSymbolicLink && validAction(entry)) filesWorkspace.followLink(entry, onOpenEditor)
            else filesWorkspace.openEditor(entry, actionVersion, actionDirectory)?.let(onOpenEditor)
        },
        onDownload = { entry ->
            actionEntry = null
            if (validAction(entry)) {
                filesWorkspace.prepareDownload(entry)
                downloadLauncher.launch(entry.name)
            }
        },
    )

    NyaTermDialog(
        show = deleteEntry != null,
        title = stringResource(R.string.files_delete_title),
        confirmLabel = stringResource(R.string.files_delete),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = !state.isOperationInProgress,
        onConfirm = {
            deleteEntry?.takeIf { validAction(it) }?.let(filesWorkspace::delete)
            deleteEntry = null
        },
        onDismiss = { deleteEntry = null },
    ) {
        NyaTermText(
            text =
                deleteEntry?.let {
                    stringResource(R.string.files_delete_summary, it.name)
                } ?: "",
            tone = NyaTermTextTone.SECONDARY,
        )
    }

    NyaTermDialog(
        show = createKind != null,
        title =
            when (createKind) {
                FilesCreateKind.FILE -> stringResource(R.string.files_new_file)
                FilesCreateKind.DIRECTORY -> stringResource(R.string.files_new_folder)
                null -> ""
            },
        confirmLabel = stringResource(R.string.files_create),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = createName.isNotBlank() && !state.isOperationInProgress,
        onConfirm = {
            when (createKind) {
                FilesCreateKind.FILE -> if (validAction()) filesWorkspace.createFile(createName)
                FilesCreateKind.DIRECTORY -> if (validAction()) filesWorkspace.createDirectory(createName)
                null -> Unit
            }
            createKind = null
            createName = ""
        },
        onDismiss = {
            createKind = null
            createName = ""
        },
    ) {
        NyaTermTextField(
            value = createName,
            onValueChange = { createName = it },
            label = stringResource(R.string.files_name),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showTransfers) {
        val transfers by filesWorkspace.transfers.collectAsStateWithLifecycle()
        FilesTransfersDialog(
            show = true,
            tasks = transfers,
            onDismiss = { showTransfers = false },
            onCancel = filesWorkspace::cancelTransfer,
            onRetry = { id ->
                filesWorkspace.retryTransfer(id)?.let { downloadLauncher.launch(it) }
            },
            onClear = filesWorkspace::clearFinishedTransfers,
            onCancelAll = filesWorkspace::cancelAllTransfers,
        )
    }
    NyaTermDialog(
        show = confirmDisconnect,
        title = stringResource(R.string.files_change_host),
        confirmLabel = stringResource(R.string.files_cancel_and_switch),
        dismissLabel = stringResource(R.string.close),
        onConfirm = {
            confirmDisconnect = false
            filesWorkspace.disconnect()
        },
        onDismiss = { confirmDisconnect = false },
    ) {
        NyaTermText(stringResource(R.string.files_switch_transfer_warning))
    }

    NyaTermDialog(
        showDrafts,
        stringResource(R.string.editor_drafts),
        stringResource(R.string.close),
        stringResource(R.string.close),
        onConfirm = { showDrafts = false },
        onDismiss = { showDrafts = false },
        showDismissButton = false,
    ) {
        if (drafts.isEmpty()) NyaTermText(stringResource(R.string.editor_no_drafts))
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            drafts.forEach { draft ->
                NyaTermListItem(
                    title = draft.target.path,
                    summary = draft.target.label,
                    onClick = {
                        showDrafts = false
                        onOpenEditor(filesWorkspace.editor.restore(draft))
                    },
                )
            }
        }
    }

    val connected = state.status == FilesConnectionStatus.CONNECTED
    val selecting = selection.isNotEmpty()
    val enabled = !state.isOperationInProgress && !state.isLoadingDirectory
    fun selectVisible() {
        selection = visibleEntries.map { it.path.value }.toSet()
    }

    NyaTermPageFrame(
        padding = padding,
        headerHeight = if (connected) 148.dp else 64.dp,
        header = {
            Column(Modifier.fillMaxWidth()) {
                if (!connected) {
                    NyaTermPageHeader(stringResource(R.string.files_title)) {
                        FilesHeaderButton(Icons.Outlined.Description, stringResource(R.string.editor_drafts)) {
                            showDrafts = true
                        }
                        FilesHeaderButton(Icons.Outlined.SwapVert, stringResource(R.string.files_transfers)) {
                            showTransfers = true
                        }
                    }
                    return@Column
                }

                if (selecting) {
                    NyaTermPageHeader(stringResource(R.string.files_selected_count, selection.size)) {
                        FilesHeaderButton(Icons.Outlined.SelectAll, stringResource(R.string.files_select_all), enabled) {
                            selectVisible()
                        }
                        FilesHeaderButton(
                            Icons.Outlined.DeleteOutline,
                            stringResource(R.string.files_delete_count, selection.size),
                            enabled,
                        ) {
                            batchEntries = state.entries.filter { it.path.value in selection }
                            batchConnectionVersion = filesWorkspace.connectionVersion
                            confirmBatchDelete = true
                        }
                        FilesHeaderButton(Icons.Outlined.Close, stringResource(R.string.close)) {
                            selection = emptySet()
                        }
                    }
                } else {
                    NyaTermPageHeader(stringResource(R.string.files_title)) {
                        FilesHeaderButton(
                            if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                            stringResource(if (searching) R.string.close else R.string.files_filter),
                        ) {
                            filter = if (searching) null else ""
                        }
                        FilesHeaderButton(
                            Icons.Outlined.Refresh,
                            stringResource(R.string.files_refresh),
                            enabled = !state.isLoadingDirectory,
                            onClick = filesWorkspace::refresh,
                        )
                        FilesCreateMenu(
                            enabled = enabled,
                            onNewFile = {
                                captureAction()
                                createName = ""
                                createKind = FilesCreateKind.FILE
                            },
                            onNewFolder = {
                                captureAction()
                                createName = ""
                                createKind = FilesCreateKind.DIRECTORY
                            },
                            onUploadFiles = {
                                filesWorkspace.prepareUpload()
                                uploadLauncher.launch(arrayOf("*/*"))
                            },
                        )
                        FilesOverflowMenu(
                            canSelect = enabled && visibleEntries.isNotEmpty(),
                            onSelectAll = ::selectVisible,
                            onDrafts = { showDrafts = true },
                            onTransfers = { showTransfers = true },
                            onTerminal = linkedSession?.let { { onOpenSession(it.id) } },
                            onSwitch = {
                                if (filesWorkspace.hasActiveTransfers) confirmDisconnect = true
                                else filesWorkspace.disconnect()
                            },
                        )
                    }
                }

                val host = state.host ?: return@Column
                val path = state.currentPath?.value.orEmpty()
                NyaTermText(
                    text = state.protocol + " · " +
                        connectionLabel(host.name, host.hostname, state.connectedUsername, host.port),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = NyaTermTextTone.SECONDARY,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
                when {
                    selecting -> NyaTermText(
                        text = if (filter.isNullOrEmpty()) path else "$path · $filter",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                    )
                    searching -> {
                        val focus = remember { FocusRequester() }
                        NyaTermSearchField(
                            filter.orEmpty(),
                            { filter = it },
                            stringResource(R.string.files_filter),
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                            height = 48.dp,
                        )
                        LaunchedEffect(Unit) { focus.requestFocus() }
                    }
                    else -> FilesPathBar(
                        path = path,
                        canNavigateUp = state.currentPath?.parentOrNull() != null,
                        onNavigateUp = filesWorkspace::navigateUp,
                        onNavigatePath = filesWorkspace::navigateToInput,
                    ) {
                        FilesBookmarks(
                            hostKey = "${host.id}:${state.connectedUsername}@${host.hostname}:${host.port}",
                            path = path,
                            onNavigate = filesWorkspace::navigateToInput,
                        )
                        FilesSortMenu(sort, onSort = { sort = it })
                    }
                }
            }
        },
    ) { contentPadding ->
        when (state.status) {
            FilesConnectionStatus.DISCONNECTED,
            FilesConnectionStatus.FAILED ->
                FilesHostPicker(
                    hosts = hosts,
                    sessions = sessions,
                    errorMessage = state.errorMessage,
                    padding = contentPadding,
                    onConnect = ::connectHost,
                    onConnectSession = onConnectSession,
                )

            FilesConnectionStatus.CONNECTING ->
                FilesConnectingState(
                    host = state.host,
                    padding = contentPadding,
                    onCancel = filesWorkspace::disconnect,
                )

            FilesConnectionStatus.CONNECTED -> {
                FilesDirectoryContent(
                    entries = visibleEntries,
                    filtered = !filter.isNullOrEmpty(),
                    selectedPaths = selection,
                    isLoading = state.isLoadingDirectory,
                    errorMessage = state.errorMessage,
                    padding = contentPadding,
                    onEntryClick = { entry ->
                        if (selection.isNotEmpty()) {
                            selection =
                                if (entry.path.value in selection) selection - entry.path.value
                                else selection + entry.path.value
                        } else if (entry.isSymbolicLink) {
                            filesWorkspace.followLink(entry, onOpenEditor)
                        } else if (entry.isDirectory) {
                            filesWorkspace.open(entry)
                        } else {
                            showActions(entry)
                        }
                    },
                    onEntryLongClick = { selection = selection + it.path.value },
                    onEntryActions = ::showActions,
                    onDismissError = filesWorkspace::clearError,
                )
            }
        }
    }
}
