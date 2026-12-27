package com.nyakang.nyaterm.core.files

import com.nyakang.nyaterm.core.diagnostics.*

import android.app.Application
import android.net.Uri
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.host.HostProfile
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

enum class FilesConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    FAILED,
}

data class FilesUiState(
    val protocol: String = "SFTP",
    val capabilities: RemoteFileCapabilities = RemoteFileCapabilities(),
    val status: FilesConnectionStatus = FilesConnectionStatus.DISCONNECTED,
    val host: HostProfile? = null,
    val connectedUsername: String? = null,
    val linkedSessionId: String? = null,
    val linkedSessionDirectory: RemotePath? = null,
    val homePath: RemotePath? = null,
    val currentPath: RemotePath? = null,
    val entries: List<RemoteFileEntry> = emptyList(),
    val backStack: List<RemotePath> = emptyList(),
    val isLoadingDirectory: Boolean = false,
    val isOperationInProgress: Boolean = false,
    val errorMessage: String? = null,
    val hostKeyVerification: KnownHostRecord? = null,
)

internal class RemoteFilesWorkspace(
    application: Application,
    private val transferManager: FileTransferManager,
    startTransferService: () -> Unit,
) : EditorConnectionAccess {
    internal val editor by lazy { RemoteEditorController(application, this) }

    internal fun validateAction(version: Long, directory: RemotePath?, entry: RemoteFileEntry? = null): Boolean {
        val current = _state.value
        val valid = isCurrentFileAction(version, connectionAttempt, directory, current,
            fileSystem?.isConnected == true, entry)
        if (!valid) _state.update {
            it.copy(errorMessage = appContext.getString(R.string.files_selection_expired))
        }
        return valid
    }

    internal fun permissionConnection(): RemoteFileSystem? = fileSystem

    internal fun openEditor(entry: RemoteFileEntry, version: Long, directory: RemotePath?): String? {
        if (!validateAction(version, directory, entry)) return null
        return try {
            editor.open(editorTarget(entry.path))
        } catch (error: Exception) {
            if (error !is CancellationException) Diagnostics.record(DiagnosticEvent.FILE_OPERATION_FAILED, error = error)
            _state.update { it.copy(errorMessage = error.message ?: error.javaClass.simpleName) }
            null
        }
    }

    internal fun editorTarget(path: RemotePath): EditorTarget {
        val current = connection ?: error("No remote connection")
        val host = _state.value.host ?: error("No remote host")
        return EditorTarget(host.id, host.hostname, host.port, current.username, path.value)
    }

    override fun editorConnection(target: EditorTarget): RemoteFileSystem {
        val current = connection ?: error("Connect to ${target.label} before saving")
        check(editorTarget(RemotePath(target.path)) == target) {
            "Connect to ${target.label} before saving"
        }
        return current.fileSystem
    }

    override fun isEditorConnectionCurrent(target: EditorTarget, fs: RemoteFileSystem): Boolean =
        runCatching {
            editorConnection(target) === fs
        }.getOrDefault(false)

    private val workspaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = application.applicationContext
    private val _state = MutableStateFlow(FilesUiState())
    val state: StateFlow<FilesUiState> = _state.asStateFlow()
    val transfers: StateFlow<List<FileTransferTask>> = transferManager.tasks

    @Volatile private var connection: FilesConnection? = null
    private val fileSystem: RemoteFileSystem?
        get() = connection?.fileSystem

    @Volatile private var connectionAttempt = 0L
    private var connectionJob: Job? = null
    private var navigationJob: Job? = null
    private var mutationJob: Job? = null

    private val transferCoordinator =
        RemoteTransferCoordinator(
            appContext,
            workspaceScope,
            _state,
            transferManager,
            { connection },
            ::handleConnectionFailure,
            ::scheduleDirectoryRefreshAfterTransfer,
            startTransferService,
        )
    val hasActiveTransfers
        get() = transferCoordinator.hasActiveTransfers

    fun prepareDownload(entry: RemoteFileEntry) = transferCoordinator.prepareDownload(entry)

    fun finishDownload(destination: Uri?) = transferCoordinator.finishDownload(destination)

    fun prepareUpload() = transferCoordinator.prepareUpload()

    fun upload(uris: List<Uri>) = transferCoordinator.upload(uris)

    fun retryTransfer(id: String) = transferCoordinator.retryTransfer(id)

    fun cancelAllTransfers() = transferCoordinator.cancelAllTransfers()

    fun cancelTransfer(id: String) = transferCoordinator.cancelTransfer(id)

    fun clearFinishedTransfers() = transferCoordinator.clearFinishedTransfers()

    private val pendingHostKeyResponse = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private val transferRefreshJob = AtomicReference<Job?>(null)

    fun connect(
        host: HostProfile,
        identity: ResolvedSshIdentity,
        initialPath: RemotePath? = null,
        linkedSessionId: String? = null,
    ) {
        if (hasActiveTransfers) {
            identity.clearSensitiveData()
            _state.update {
                it.copy(errorMessage = appContext.getString(R.string.files_finish_transfers_first))
            }
            return
        }
        val attempt = ++connectionAttempt
        mutationJob?.cancel()
        pendingHostKeyResponse.getAndSet(null)?.complete(false)
        connectionJob?.cancel()
        navigationJob?.cancel()
        transferRefreshJob.getAndSet(null)?.cancel()
        closeFileSystem()
        _state.value =
            FilesUiState(
                status = FilesConnectionStatus.CONNECTING,
                host = host,
                linkedSessionId = linkedSessionId,
            )

        connectionJob = workspaceScope.launch {
            var connectedFileSystem: RemoteFileSystem? = null
            try {
                val job = currentCoroutineContext()[Job]
                connectedFileSystem =
                    SftpRemoteFileSystem.connect(
                        context = appContext,
                        host = host,
                        identity = identity,
                        onHostKeyVerification = { record ->
                            if (connectionAttempt == attempt && job?.isActive == true)
                                requestHostKeyVerification(record)
                            else false
                        },
                    )
                val home = connectedFileSystem.home()
                var openedPath = initialPath ?: home
                val entries =
                    try {
                        connectedFileSystem.list(openedPath)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        if (openedPath == home) throw error
                        Diagnostics.record(DiagnosticEvent.FILE_OPERATION_FAILED, error = error)
                        openedPath = home
                        connectedFileSystem.list(home)
                    }
                connection =
                    FilesConnection(
                        key = connectionKey(host, identity.username),
                        label = "${identity.username}@${host.hostname}:${host.port}",
                        username = identity.username,
                        fileSystem = connectedFileSystem,
                    )
                transferManager.refreshRetryAvailability()
                _state.value =
                    FilesUiState(
                        status = FilesConnectionStatus.CONNECTED,
                        protocol = if (connectedFileSystem is ScpRemoteFileSystem) "SSH Exec" else "SFTP",
                        capabilities = connectedFileSystem.capabilities,
                        errorMessage = if (connectedFileSystem is ScpRemoteFileSystem) {
                            val fallback = appContext.getString(R.string.files_missing_sftp, "SSH Exec")
                            if (connectedFileSystem.capabilities.detailedMetadata) fallback
                            else fallback + " " + appContext.getString(R.string.files_exec_limited_metadata)
                        } else null,
                        host = host,
                        connectedUsername = identity.username,
                        linkedSessionId = linkedSessionId,
                        linkedSessionDirectory = initialPath?.takeIf { it == openedPath },
                        homePath = home,
                        currentPath = openedPath,
                        entries = entries,
                    )
            } catch (error: CancellationException) {
                connectedFileSystem?.let { fs ->
                    workspaceScope.launch(Dispatchers.IO) { fs.close() }
                }
                throw error
            } catch (error: Throwable) {
                if (connectedFileSystem != null) Diagnostics.record(DiagnosticEvent.FILE_OPERATION_FAILED, error = error)
                connectedFileSystem?.let { fs ->
                    workspaceScope.launch(Dispatchers.IO) { fs.close() }
                }
                if (connectionAttempt == attempt) {
                    _state.update {
                        it.copy(
                            status = FilesConnectionStatus.FAILED,
                            isLoadingDirectory = false,
                            errorMessage = connectionError(error),
                            hostKeyVerification = null,
                        )
                    }
                }
            } finally {
                identity.clearSensitiveData()
            }
        }
    }

    fun disconnect() {
        connectionAttempt++
        cancelAllTransfers()
        mutationJob?.cancel()
        connectionJob?.cancel()
        navigationJob?.cancel()
        transferRefreshJob.getAndSet(null)?.cancel()
        pendingHostKeyResponse.getAndSet(null)?.complete(false)
        closeFileSystem()
        _state.value = FilesUiState()
    }

    private fun connectionError(error: Throwable): String {
        val detail = error.message ?: error.javaClass.simpleName
        val label = when {
            detail.contains("auth fail", true) -> R.string.files_auth_error
            detail.contains("timeout", true) || error is java.net.SocketTimeoutException -> R.string.files_timeout_error
            error is java.net.SocketException || error is java.net.UnknownHostException -> R.string.files_network_error
            error is com.jcraft.jsch.SftpException && error.id == 3 -> R.string.files_access_error
            else -> return detail
        }
        return appContext.getString(label) + " · " + detail
    }

    fun followLink(entry: RemoteFileEntry, onEditor: (String) -> Unit) {
        val fs = fileSystem ?: return
        if (!fs.capabilities.resolveLinks) {
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_exec_link_unavailable)) }
            return
        }
        val version = connectionAttempt
        val directory = state.value.currentPath
        workspaceScope.launch {
            try {
                val path = fs.resolve(entry.path)
                val target = fs.stat(path)
                require(!target.isSymbolicLink)
                if (!validateAction(version, directory, entry)) return@launch
                if (target.isDirectory) navigateTo(path, pushCurrent = true)
                else onEditor(editor.open(editorTarget(path)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (fileSystem === fs) _state.update {
                    it.copy(errorMessage = appContext.getString(R.string.files_bad_link, error.message.orEmpty()))
                }
            }
        }
    }

    fun open(entry: RemoteFileEntry) {
        if (!entry.isDirectory) return
        navigateTo(entry.path, pushCurrent = true)
    }

    fun navigateBack(): Boolean {
        val current = _state.value
        val target = current.backStack.lastOrNull() ?: return false
        navigateTo(
            target,
            pushCurrent = false,
            nextBackStack = current.backStack.dropLast(1),
        )
        return true
    }

    fun navigateUp() {
        val current = _state.value
        val path = current.currentPath ?: return
        val target = path.parentOrNull() ?: return
        navigateTo(target, pushCurrent = true)
    }

    override fun refresh() {
        val path = _state.value.currentPath ?: return
        navigateTo(path, pushCurrent = false, nextBackStack = _state.value.backStack)
    }

    fun syncLinkedSessionDirectory(sessionId: String, directory: RemotePath) {
        val current = _state.value
        if (current.linkedSessionId != sessionId) return
        val shouldFollow =
            current.linkedSessionDirectory == null ||
                current.currentPath == current.linkedSessionDirectory
        _state.update { it.copy(linkedSessionDirectory = directory) }
        if (shouldFollow && current.currentPath != directory) {
            navigateTo(directory, pushCurrent = false, nextBackStack = current.backStack)
        }
    }

    fun navigateToInput(rawPath: String) {
        val value = rawPath.trim()
        if (value.isEmpty()) return
        val current = _state.value
        val target =
            when {
                value == "~" -> current.homePath
                value.startsWith("~/") ->
                    current.homePath?.let { home ->
                        RemotePath(home.value.trimEnd('/') + "/" + value.removePrefix("~/"))
                    }
                value.startsWith("/") -> RemotePath(value)
                else -> current.currentPath?.let { RemotePath(it.value.trimEnd('/') + "/" + value) }
            } ?: return
        navigateTo(target, pushCurrent = true)
    }

    fun createFile(name: String) {
        mutateCurrentDirectory {
            createFile(requireCurrentPath().child(validateRemoteFileName(name)))
        }
    }

    fun createDirectory(name: String) {
        mutateCurrentDirectory {
            createDirectory(requireCurrentPath().child(validateRemoteFileName(name)))
        }
    }

    fun rename(entry: RemoteFileEntry, newName: String) {
        mutateCurrentDirectory {
            val parent =
                entry.path.parentOrNull()
                    ?: throw IllegalArgumentException("Root path cannot be renamed")
            rename(entry.path, parent.child(validateRemoteFileName(newName)))
        }
    }

    val connectionVersion: Long
        get() = connectionAttempt

    fun deleteEntries(entries: List<RemoteFileEntry>, expectedConnectionVersion: Long) {
        if (connectionAttempt != expectedConnectionVersion) {
            _state.update {
                it.copy(errorMessage = appContext.getString(R.string.files_selection_expired))
            }
            return
        }
        val allowed = _state.value.entries.map { it.path }.toSet()
        val targets = entries.filter { it.path in allowed }.distinctBy { it.path }
        if (targets.isEmpty()) return
        mutateCurrentDirectory {
            // Sequential, stop on first failure; report its path and refresh partial results.
            for (entry in targets) {
                try {
                    delete(entry.path)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    runCatching { list(requireCurrentPath()) }
                        .getOrNull()
                        ?.let { updated ->
                            _state.update { it.copy(entries = updated) }
                        }
                    throw IllegalStateException("${entry.path}: ${e.message}", e)
                }
            }
        }
    }

    fun delete(entry: RemoteFileEntry) {
        mutateCurrentDirectory {
            delete(entry.path)
        }
    }

    private fun handleConnectionFailure(fs: RemoteFileSystem) {
        if (fileSystem !== fs || fs.isConnected) return
        navigationJob?.cancel()
        mutationJob?.cancel()
        closeFileSystem()
        _state.update {
            it.copy(
                status = FilesConnectionStatus.FAILED,
                isLoadingDirectory = false,
                isOperationInProgress = false,
                errorMessage = appContext.getString(R.string.files_retry_reconnect),
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun respondHostKeyVerification(accepted: Boolean) {
        pendingHostKeyResponse.getAndSet(null)?.complete(accepted)
        _state.update { it.copy(hostKeyVerification = null) }
    }

    private fun navigateTo(
        target: RemotePath,
        pushCurrent: Boolean,
        nextBackStack: List<RemotePath>? = null,
    ) {
        val fs = fileSystem ?: return
        val before = _state.value
        navigationJob?.cancel()
        navigationJob = workspaceScope.launch {
            _state.update { it.copy(isLoadingDirectory = true, errorMessage = null) }
            try {
                val entries = fs.list(target)
                if (fileSystem !== fs) return@launch
                val backStack =
                    nextBackStack
                        ?: if (pushCurrent) {
                            before.currentPath?.let { before.backStack + it } ?: before.backStack
                        } else {
                            before.backStack
                        }
                _state.update {
                    it.copy(
                        status = FilesConnectionStatus.CONNECTED,
                        currentPath = target,
                        entries = entries,
                        backStack = backStack,
                        isLoadingDirectory = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Diagnostics.record(DiagnosticEvent.FILE_OPERATION_FAILED, error = error)
                if (fileSystem !== fs) return@launch
                if (!fs.isConnected) {
                    handleConnectionFailure(fs)
                    return@launch
                }
                _state.update {
                    it.copy(
                        isLoadingDirectory = false,
                        errorMessage = error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }

    private fun mutateCurrentDirectory(operation: suspend RemoteFileSystem.() -> Unit) {
        val fs = fileSystem ?: return
        if (_state.value.isOperationInProgress) return
        mutationJob = workspaceScope.launch {
            _state.update { it.copy(isOperationInProgress = true, errorMessage = null) }
            try {
                fs.operation()
                val path = _state.value.currentPath ?: return@launch
                val entries = fs.list(path)
                if (fileSystem !== fs || _state.value.currentPath != path) return@launch
                _state.update {
                    it.copy(
                        entries = entries,
                        isOperationInProgress = false,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Diagnostics.record(DiagnosticEvent.FILE_OPERATION_FAILED, error = error)
                if (fileSystem !== fs) return@launch
                if (!fs.isConnected) {
                    handleConnectionFailure(fs)
                    return@launch
                }
                _state.update {
                    it.copy(
                        isOperationInProgress = false,
                        errorMessage = error.message ?: error.javaClass.simpleName,
                    )
                }
            } finally {
                if (fileSystem === fs) _state.update { it.copy(isOperationInProgress = false) }
            }
        }
    }

    private fun scheduleDirectoryRefreshAfterTransfer(
        fs: RemoteFileSystem,
        directory: RemotePath,
    ) {
        val job = workspaceScope.launch {
            delay(TRANSFER_REFRESH_DEBOUNCE_MS)
            if (fileSystem !== fs || _state.value.currentPath != directory) return@launch
            val entries = runCatching { fs.list(directory) }.getOrNull() ?: return@launch
            _state.update { current ->
                if (fileSystem === fs && current.currentPath == directory) {
                    current.copy(entries = entries)
                } else {
                    current
                }
            }
        }
        transferRefreshJob.getAndSet(job)?.cancel()
    }

    private fun RemoteFileSystem.requireCurrentPath(): RemotePath =
        _state.value.currentPath ?: throw IllegalStateException("No remote directory is open")

    private fun requestHostKeyVerification(record: KnownHostRecord): Boolean {
        val response = CompletableDeferred<Boolean>()
        pendingHostKeyResponse.getAndSet(response)?.complete(false)
        _state.update { it.copy(hostKeyVerification = record) }
        return try {
            runBlocking {
                withTimeoutOrNull(HOST_KEY_PROMPT_TIMEOUT_MS) {
                    response.await()
                } ?: false
            }
        } finally {
            if (pendingHostKeyResponse.compareAndSet(response, null)) {
                _state.update { it.copy(hostKeyVerification = null) }
            }
        }
    }

    private fun closeFileSystem() {
        val current = fileSystem
        connection = null
        transferManager.refreshRetryAvailability()
        transferCoordinator.clearPendingPickers()
        if (current != null) workspaceScope.launch(Dispatchers.IO) { current.close() }
    }

    private fun connectionKey(host: HostProfile, username: String): String =
        listOf(host.hostname, host.port.toString(), username).joinToString("\u0000")

    private companion object {
        const val HOST_KEY_PROMPT_TIMEOUT_MS = 120_000L
        const val TRANSFER_REFRESH_DEBOUNCE_MS = 250L
    }
}

internal fun isCurrentFileAction(
    expectedVersion: Long,
    version: Long,
    directory: RemotePath?,
    state: FilesUiState,
    connected: Boolean,
    entry: RemoteFileEntry? = null,
): Boolean = expectedVersion == version && connected &&
    state.status == FilesConnectionStatus.CONNECTED && directory != null &&
    state.currentPath == directory && (entry == null || state.entries.any { it.path == entry.path })
