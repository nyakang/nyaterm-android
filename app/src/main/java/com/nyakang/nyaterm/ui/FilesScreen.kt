package com.nyakang.nyaterm.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.files.RemotePath
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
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
    filesViewModel: FilesViewModel,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onConnectSession: (String) -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val state by filesViewModel.state.collectAsStateWithLifecycle()
    val transfers by filesViewModel.transfers.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val linkedSession = sessions.firstOrNull { it.id == state.linkedSessionId }

    LaunchedEffect(linkedSession?.id, linkedSession?.currentRemoteDirectory) {
        val sessionId = linkedSession?.id ?: return@LaunchedEffect
        val directory = linkedSession.currentRemoteDirectory ?: return@LaunchedEffect
        filesViewModel.syncLinkedSessionDirectory(sessionId, RemotePath(directory))
    }

    var pendingPasswordHost by remember { mutableStateOf<HostProfile?>(null) }
    var pendingDownloadEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var actionEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var renameEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var createKind by rememberSaveable { mutableStateOf<FilesCreateKind?>(null) }
    var createName by rememberSaveable { mutableStateOf("") }
    var renameName by rememberSaveable { mutableStateOf("") }
    var showPathDialog by rememberSaveable { mutableStateOf(false) }
    var showTransfers by rememberSaveable { mutableStateOf(false) }
    var pathInput by rememberSaveable { mutableStateOf("") }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            filesViewModel.upload(uris)
            showTransfers = true
        }
    }
    val downloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val entry = pendingDownloadEntry
        pendingDownloadEntry = null
        if (uri != null && entry != null) {
            filesViewModel.download(entry, uri)
            showTransfers = true
        }
    }

    val directoryBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = directoryBackState,
        isBackEnabled = state.status == FilesConnectionStatus.CONNECTED &&
            state.backStack.isNotEmpty(),
        onBackCompleted = { filesViewModel.navigateBack() },
    )

    fun connectHost(host: HostProfile) {
        scope.launch {
            val identity = runCatching { onResolveHostIdentity(host) }
                .onFailure {
                    Toast.makeText(
                        context,
                        it.message ?: resources.getString(R.string.files_connect_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .getOrNull() ?: return@launch
            val password = identity.auth as? ResolvedSshAuth.Password
            if (password != null && password.secret == null) {
                pendingPasswordHost = host
            } else {
                filesViewModel.connect(host, identity)
            }
        }
    }

    HostConnectionDialog(
        host = pendingPasswordHost,
        onDismiss = { pendingPasswordHost = null },
        onResolveHostIdentity = onResolveHostIdentity,
        onOpenHost = { host, identity ->
            filesViewModel.connect(host, identity)
        },
    )

    FilesTransferDialog(
        show = showTransfers,
        tasks = transfers,
        onDismiss = { showTransfers = false },
        onCancel = filesViewModel::cancelTransfer,
        onClearFinished = filesViewModel::clearFinishedTransfers,
    )

    state.hostKeyVerification?.let { record ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.host_key_verify_title),
            confirmLabel = stringResource(R.string.host_key_trust_connect),
            dismissLabel = stringResource(R.string.close),
            onConfirm = { filesViewModel.respondHostKeyVerification(true) },
            onDismiss = { filesViewModel.respondHostKeyVerification(false) },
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

    FilesEntryActionDialog(
        entry = actionEntry,
        onDismiss = { actionEntry = null },
        onRename = { entry ->
            actionEntry = null
            renameEntry = entry
            renameName = entry.name
        },
        onDelete = { entry ->
            actionEntry = null
            deleteEntry = entry
        },
        onDownload = { entry ->
            actionEntry = null
            pendingDownloadEntry = entry
            downloadLauncher.launch(entry.name)
        },
    )

    NyaTermDialog(
        show = renameEntry != null,
        title = stringResource(R.string.files_rename),
        confirmLabel = stringResource(R.string.files_rename),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = renameName.isNotBlank() && !state.isOperationInProgress,
        onConfirm = {
            renameEntry?.let { filesViewModel.rename(it, renameName) }
            renameEntry = null
            renameName = ""
        },
        onDismiss = {
            renameEntry = null
            renameName = ""
        },
    ) {
        NyaTermTextField(
            value = renameName,
            onValueChange = { renameName = it },
            label = stringResource(R.string.files_name),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    NyaTermDialog(
        show = deleteEntry != null,
        title = stringResource(R.string.files_delete_title),
        confirmLabel = stringResource(R.string.files_delete),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = !state.isOperationInProgress,
        onConfirm = {
            deleteEntry?.let(filesViewModel::delete)
            deleteEntry = null
        },
        onDismiss = { deleteEntry = null },
    ) {
        NyaTermText(
            text = deleteEntry?.let {
                stringResource(R.string.files_delete_summary, it.name)
            } ?: "",
            tone = NyaTermTextTone.SECONDARY,
        )
    }

    NyaTermDialog(
        show = createKind != null,
        title = when (createKind) {
            FilesCreateKind.FILE -> stringResource(R.string.files_new_file)
            FilesCreateKind.DIRECTORY -> stringResource(R.string.files_new_folder)
            null -> ""
        },
        confirmLabel = stringResource(R.string.files_create),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = createName.isNotBlank() && !state.isOperationInProgress,
        onConfirm = {
            when (createKind) {
                FilesCreateKind.FILE -> filesViewModel.createFile(createName)
                FilesCreateKind.DIRECTORY -> filesViewModel.createDirectory(createName)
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

    NyaTermDialog(
        show = showPathDialog,
        title = stringResource(R.string.files_go_to),
        confirmLabel = stringResource(R.string.files_go_to),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = pathInput.isNotBlank(),
        onConfirm = {
            filesViewModel.navigateToInput(pathInput)
            showPathDialog = false
        },
        onDismiss = { showPathDialog = false },
    ) {
        NyaTermTextField(
            value = pathInput,
            onValueChange = { pathInput = it },
            label = stringResource(R.string.files_path),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermText(
            text = stringResource(R.string.files_path_hint),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }

    val connected = state.status == FilesConnectionStatus.CONNECTED
    val headerHeight = if (connected) 112.dp else 64.dp

    NyaTermPageFrame(
        padding = padding,
        headerHeight = headerHeight,
        header = {
            Column(modifier = Modifier.fillMaxWidth()) {
                NyaTermPageHeader(title = stringResource(R.string.files_title)) {
                    if (connected) {
                        FilesHeaderButton(
                            icon = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.files_refresh),
                            enabled = !state.isLoadingDirectory,
                            onClick = filesViewModel::refresh,
                        )
                    }
                    if (transfers.isNotEmpty()) {
                        FilesHeaderButton(
                            icon = Icons.Outlined.SwapVert,
                            contentDescription = stringResource(R.string.files_transfers),
                            onClick = { showTransfers = true },
                        )
                    }
                    if (connected) {
                        state.linkedSessionId?.let { sessionId ->
                            FilesHeaderButton(
                                icon = Icons.Outlined.Terminal,
                                contentDescription = stringResource(R.string.files_open_linked_session),
                                onClick = { onOpenSession(sessionId) },
                            )
                        }
                    }
                    if (connected) {
                        FilesHeaderButton(
                            icon = Icons.Outlined.SwapHoriz,
                            contentDescription = stringResource(R.string.files_change_host),
                            onClick = filesViewModel::disconnect,
                        )
                    }
                }
                if (connected) {
                    FilesPathBar(
                        path = state.currentPath?.value.orEmpty(),
                        canNavigateUp = state.currentPath?.parentOrNull() != null,
                        onNavigateUp = filesViewModel::navigateUp,
                        onEditPath = {
                            pathInput = state.currentPath?.value.orEmpty()
                            showPathDialog = true
                        },
                    )
                }
            }
        },
    ) { contentPadding ->
        when (state.status) {
            FilesConnectionStatus.DISCONNECTED,
            FilesConnectionStatus.FAILED,
            -> FilesHostPicker(
                hosts = hosts,
                sessions = sessions,
                errorMessage = state.errorMessage,
                padding = contentPadding,
                onConnect = ::connectHost,
                onConnectSession = onConnectSession,
            )

            FilesConnectionStatus.CONNECTING -> FilesConnectingState(
                host = state.host,
                padding = contentPadding,
                onCancel = filesViewModel::disconnect,
            )

            FilesConnectionStatus.CONNECTED -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    FilesDirectoryContent(
                        entries = state.entries,
                        isLoading = state.isLoadingDirectory,
                        errorMessage = state.errorMessage,
                        padding = contentPadding,
                        onEntryClick = { entry ->
                            if (entry.isDirectory) {
                                filesViewModel.open(entry)
                            } else {
                                actionEntry = entry
                            }
                        },
                        onEntryLongClick = { actionEntry = it },
                        onDismissError = filesViewModel::clearError,
                    )
                    FilesCreateFab(
                        enabled = !state.isOperationInProgress && !state.isLoadingDirectory,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(
                                end = 20.dp,
                                bottom = contentPadding.calculateBottomPadding() + 20.dp,
                            ),
                        onNewFile = {
                            createName = ""
                            createKind = FilesCreateKind.FILE
                        },
                        onNewFolder = {
                            createName = ""
                            createKind = FilesCreateKind.DIRECTORY
                        },
                        onUploadFiles = {
                            uploadLauncher.launch(arrayOf("*/*"))
                        },
                    )
                }
            }
        }
    }
}
