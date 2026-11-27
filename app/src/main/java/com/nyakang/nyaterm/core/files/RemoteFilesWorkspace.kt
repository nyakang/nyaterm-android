package com.nyakang.nyaterm.core.files

import android.app.Application
import android.net.Uri
import android.content.Intent
import android.os.CancellationSignal
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException
import android.provider.OpenableColumns
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.service.FileTransferService
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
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
) : EditorConnectionAccess {
    internal val editor by lazy { RemoteEditorController(application, this) }

    internal fun editorTarget(path: RemotePath): EditorTarget {
        val current = connection ?: error("No remote connection")
        val host = _state.value.host ?: error("No remote host")
        return EditorTarget(host.id, host.hostname, host.port, current.username, path.value)
    }

    override fun editorConnection(target: EditorTarget): RemoteFileSystem {
        val current = connection ?: error("Connect to ${target.label} before saving")
        check(editorTarget(RemotePath(target.path)) == target) { "Connect to ${target.label} before saving" }
        return current.fileSystem
    }

    override fun isEditorConnectionCurrent(target: EditorTarget, fs: RemoteFileSystem): Boolean =
        runCatching { editorConnection(target) === fs }.getOrDefault(false)

    private val workspaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = application.applicationContext
    private val _state = MutableStateFlow(FilesUiState())
    val state: StateFlow<FilesUiState> = _state.asStateFlow()
    private val transferManager = (application as NyaTermApplication).fileTransferManager
    val transfers: StateFlow<List<FileTransferTask>> = transferManager.tasks

    @Volatile private var connection: Connection? = null
    private val fileSystem: RemoteFileSystem? get() = connection?.fileSystem
    private val uriPermissions = mutableMapOf<Pair<Uri, Int>, Int>()
    private val downloadCache = File(appContext.cacheDir, "file-transfers")
    private val cacheReady = workspaceScope.launch(Dispatchers.IO) {
        // A new workspace is created only once per process; these are abandoned staging files.
        downloadCache.listFiles()?.filter { it.name.startsWith("download-") && it.extension == "part" }
            ?.forEach { it.delete() }
    }
    @Volatile private var connectionAttempt = 0L
    private var connectionJob: Job? = null
    private var navigationJob: Job? = null
    private var mutationJob: Job? = null
    private var pendingDownload: PendingDownload? = null
    private var pendingUpload: Pair<RemoteFileSystem, RemotePath>? = null

    val hasActiveTransfers: Boolean
        get() = transfers.value.any { it.status.isActive }

    fun prepareDownload(entry: RemoteFileEntry) {
        pendingDownload = connection?.let { PendingDownload(it, entry.name, entry.path, entry.sizeBytes) }
    }

    fun finishDownload(destination: Uri?) {
        val pending = pendingDownload
        pendingDownload = null
        if (destination == null) return
        if (pending == null || pending.connection !== connection) {
            discardPickedDocument(destination)
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_picker_expired)) }
            return
        }
        val key = pending.connection.key
        val operation = downloadOperation(key, pending.path, pending.size, destination)
        val id = if (pending.retryId != null) {
            transferManager.retry(pending.retryId, operation)
        } else {
            transferManager.enqueue(
                direction = FileTransferDirection.DOWNLOAD,
                name = pending.name,
                remotePath = pending.path,
                totalBytes = pending.size,
                connectionKey = pending.connection.key,
                hostLabel = pending.connection.label,
                retryNeedsDestination = true,
                canRetry = { canUseConnection(key) },
                onFailure = operation.onFailure,
                onDiscard = operation.onDiscard,
                transfer = operation.transfer,
            )
        }
        if (id == null) {
            discardPickedDocument(destination)
            operation.onDiscard()
        } else ensureTransferService()
    }

    fun prepareUpload() {
        pendingUpload = fileSystem?.let { fs -> _state.value.currentPath?.let { fs to it } }
    }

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
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_finish_transfers_first)) }
            return
        }
        val attempt = ++connectionAttempt
        mutationJob?.cancel()
        pendingHostKeyResponse.getAndSet(null)?.complete(false)
        connectionJob?.cancel()
        navigationJob?.cancel()
        transferRefreshJob.getAndSet(null)?.cancel()
        closeFileSystem()
        _state.value = FilesUiState(
            status = FilesConnectionStatus.CONNECTING,
            host = host,
            linkedSessionId = linkedSessionId,
        )

        connectionJob = workspaceScope.launch {
            var connectedFileSystem: RemoteFileSystem? = null
            try {
                val job = currentCoroutineContext()[Job]
                connectedFileSystem = SftpRemoteFileSystem.connect(
                    context = appContext,
                    host = host,
                    identity = identity,
                    onHostKeyVerification = { record ->
                        if (connectionAttempt == attempt && job?.isActive == true) requestHostKeyVerification(record) else false
                    },
                )
                val home = connectedFileSystem.home()
                var openedPath = initialPath ?: home
                val entries = try {
                    connectedFileSystem.list(openedPath)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (openedPath == home) throw error
                    openedPath = home
                    connectedFileSystem.list(home)
                }
                connection = Connection(
                    key = connectionKey(host, identity.username),
                    label = "${identity.username}@${host.hostname}:${host.port}",
                    username = identity.username,
                    fileSystem = connectedFileSystem,
                )
                transferManager.refreshRetryAvailability()
                _state.value = FilesUiState(
                    status = FilesConnectionStatus.CONNECTED,
                    host = host,
                    connectedUsername = identity.username,
                    linkedSessionId = linkedSessionId,
                    linkedSessionDirectory = initialPath?.takeIf { it == openedPath },
                    homePath = home,
                    currentPath = openedPath,
                    entries = entries,
                )
            } catch (error: CancellationException) {
                connectedFileSystem?.let { fs -> workspaceScope.launch(Dispatchers.IO) { fs.close() } }
                throw error
            } catch (error: Throwable) {
                connectedFileSystem?.let { fs -> workspaceScope.launch(Dispatchers.IO) { fs.close() } }
                if (connectionAttempt == attempt) {
                    _state.update {
                        it.copy(
                            status = FilesConnectionStatus.FAILED,
                            isLoadingDirectory = false,
                            errorMessage = error.message ?: error.javaClass.simpleName,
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
        val shouldFollow = current.linkedSessionDirectory == null ||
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
        val target = when {
            value == "~" -> current.homePath
            value.startsWith("~/") -> current.homePath?.let { home ->
                RemotePath(
                    home.value.trimEnd('/') + "/" + value.removePrefix("~/"),
                )
            }
            value.startsWith("/") -> RemotePath(value)
            else -> current.currentPath?.let { RemotePath(it.value.trimEnd('/') + "/" + value) }
        } ?: return
        navigateTo(target, pushCurrent = true)
    }

    fun createFile(name: String) {
        mutateCurrentDirectory {
            createFile(requireCurrentPath().child(validateName(name)))
        }
    }

    fun createDirectory(name: String) {
        mutateCurrentDirectory {
            createDirectory(requireCurrentPath().child(validateName(name)))
        }
    }

    fun rename(entry: RemoteFileEntry, newName: String) {
        mutateCurrentDirectory {
            val parent = entry.path.parentOrNull()
                ?: throw IllegalArgumentException("Root path cannot be renamed")
            rename(entry.path, parent.child(validateName(newName)))
        }
    }

    val connectionVersion: Long get() = connectionAttempt

    fun deleteEntries(entries: List<RemoteFileEntry>, expectedConnectionVersion: Long) {
        if (connectionAttempt != expectedConnectionVersion) {
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_selection_expired)) }
            return
        }
        val allowed = _state.value.entries.map { it.path }.toSet()
        val targets = entries.filter { it.path in allowed }.distinctBy { it.path }
        if (targets.isEmpty()) return
        mutateCurrentDirectory {
            // Sequential, stop on first failure; report its path and refresh partial results.
            for (entry in targets) {
                try { delete(entry.path) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) {
                    runCatching { list(requireCurrentPath()) }.getOrNull()?.let { updated ->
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

    fun upload(uris: List<Uri>) {
        val pending = pendingUpload
        pendingUpload = null
        if (uris.isEmpty()) return
        val binding = connection
        if (pending == null || pending.first !== binding?.fileSystem) {
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_picker_expired)) }
            return
        }
        val targetDirectory = pending.second
        val key = binding.key
        val label = binding.label
        for (uri in uris) {
            val provisionalName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "upload"
            val releasePermission = retainUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            transferManager.enqueue(
                direction = FileTransferDirection.UPLOAD,
                name = provisionalName,
                remotePath = targetDirectory.child(provisionalName),
                totalBytes = null,
                connectionKey = key,
                hostLabel = label,
                canRetry = { canUseConnection(key) },
                onDiscard = releasePermission,
            ) { progress ->
                withTransferConnection(key) { fs ->
                    // Metadata queries and streams both belong to the bounded, foreground task.
                    val signal = CancellationSignal()
                    AutoCloseable { signal.cancel() }.useForTransfer {
                        val metadata = runInterruptible { queryDocumentMetadata(uri, signal) }
                        val name = validateName(metadata.name)
                        val target = targetDirectory.child(name)
                        progress.metadata(name, target, metadata.sizeBytes)
                        val descriptor = runInterruptible {
                            appContext.contentResolver.openAssetFileDescriptor(uri, "r", signal)
                                ?: throw IOException("Unable to open selected document")
                        }
                        descriptor.useForTransfer { asset ->
                            asset.createInputStream().useForTransfer { input -> fs.upload(input, target, metadata.sizeBytes, progress) }
                        }
                    }
                    scheduleDirectoryRefreshAfterTransfer(fs, targetDirectory)
                }
            }
        }
        ensureTransferService()
    }

    /** Downloads always ask for a fresh document; failed/canceled documents have been removed. */
    fun retryTransfer(id: String): String? {
        transferManager.refreshRetryAvailability()
        val task = transfers.value.firstOrNull { it.id == id } ?: return null
        val binding = connection
        if (!task.retryAvailable || binding == null || task.connectionKey != binding.key) {
            _state.update { it.copy(errorMessage = appContext.getString(R.string.files_retry_reconnect)) }
            return null
        }
        if (task.direction == FileTransferDirection.DOWNLOAD) {
            pendingDownload = PendingDownload(binding, task.name, task.remotePath, task.totalBytes, task.id)
            return task.name
        }
        transferManager.retry(id)?.let { ensureTransferService() }
        return null
    }

    fun cancelAllTransfers() {
        transferManager.cancelActive()
    }

    private fun downloadOperation(key: String, path: RemotePath, size: Long?, destination: Uri): FileTransferOperation {
        val releasePermission = retainUriPermission(destination, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val cleanup = {
            try { deletePickedDocument(destination) } finally { releasePermission() }
        }
        return FileTransferOperation(
            transfer = { progress ->
                val signal = CancellationSignal()
                AutoCloseable { signal.cancel() }.useForTransfer {
                    stagedDownload(
                        cacheDirectory = downloadCache,
                        openDestination = {
                            val asset = appContext.contentResolver.openAssetFileDescriptor(destination, "wt", signal)
                                ?: throw IOException("Unable to open destination document")
                            try { asset.createOutputStream() } catch (error: Exception) { asset.close(); throw error }
                        },
                        deleteDestination = cleanup,
                        prepare = { cacheReady.join() },
                        receive = { output, onProgress ->
                            withTransferConnection(key) { fs -> fs.download(path, output, size, onProgress) }
                        },
                    ).transfer(progress)
                }
            },
            onFailure = { runInterruptible { cleanup() } },
            onDiscard = releasePermission,
        )
    }

    private fun canUseConnection(key: String): Boolean =
        connection?.let { it.key == key && it.fileSystem.isConnected } == true

    private suspend fun withTransferConnection(key: String, action: suspend (RemoteFileSystem) -> Unit) {
        val binding = connection?.takeIf { it.key == key }
            ?: error(appContext.getString(R.string.files_retry_reconnect))
        try {
            check(binding.fileSystem.isConnected) { appContext.getString(R.string.files_retry_reconnect) }
            action(binding.fileSystem)
        } finally {
            if (!binding.fileSystem.isConnected) workspaceScope.launch { handleConnectionFailure(binding.fileSystem) }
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

    private fun retainUriPermission(uri: Uri, flags: Int): () -> Unit {
        val key = uri to flags
        if (uriPermissions.getOrDefault(key, 0) == 0) {
            if (runCatching { appContext.contentResolver.takePersistableUriPermission(uri, flags) }.isFailure) return {}
        }
        uriPermissions[key] = uriPermissions.getOrDefault(key, 0) + 1
        val released = AtomicBoolean(false)
        return {
            if (released.compareAndSet(false, true)) workspaceScope.launch {
                val remaining = uriPermissions.getOrDefault(key, 1) - 1
                if (remaining > 0) uriPermissions[key] = remaining
                else {
                    uriPermissions.remove(key)
                    runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, flags) }
                }
            }
        }
    }

    private fun deletePickedDocument(uri: Uri) {
        try {
            if (!DocumentsContract.deleteDocument(appContext.contentResolver, uri)) {
                throw IOException("Document provider refused deletion")
            }
        } catch (error: java.io.FileNotFoundException) {
            // The user/provider already removed the newly created document.
        } catch (error: Exception) {
            throw IOException(appContext.getString(R.string.files_download_cleanup_failed), error)
        }
    }

    private fun discardPickedDocument(uri: Uri) {
        workspaceScope.launch(Dispatchers.IO) {
            runCatching { deletePickedDocument(uri) }.onFailure { error ->
                _state.update { it.copy(errorMessage = error.message) }
            }
        }
    }

    private fun ensureTransferService() {
        try {
            FileTransferService.ensureRunning(appContext)
        } catch (error: Exception) {
            transferManager.cancelActive()
            _state.update { it.copy(errorMessage = error.message ?: error.javaClass.simpleName) }
        }
    }

    fun cancelTransfer(id: String) {
        transferManager.cancel(id)
    }

    fun clearFinishedTransfers() {
        transferManager.clearFinished()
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
                val backStack = nextBackStack ?: if (pushCurrent) {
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

    private fun queryDocumentMetadata(uri: Uri, signal: CancellationSignal): DocumentMetadata {
        var displayName: String? = null
        var size: Long? = null
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
            signal,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        val fallbackName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf(String::isNotBlank)
            ?: "upload"
        return DocumentMetadata(
            name = displayName?.takeIf(String::isNotBlank) ?: fallbackName,
            sizeBytes = size?.takeIf { it >= 0L },
        )
    }

    private fun RemoteFileSystem.requireCurrentPath(): RemotePath =
        _state.value.currentPath ?: throw IllegalStateException("No remote directory is open")

    private fun validateName(raw: String): String {
        val name = raw.trim()
        require(name.isNotEmpty()) { "Name must not be empty" }
        require(name != "." && name != "..") { "Invalid file name" }
        require('/' !in name && '\u0000' !in name) { "Name must not contain path separators" }
        return name
    }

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
        pendingUpload = null
        pendingDownload = null
        if (current != null) workspaceScope.launch(Dispatchers.IO) { current.close() }
    }

    private data class Connection(val key: String, val label: String, val username: String, val fileSystem: RemoteFileSystem)

    private data class PendingDownload(
        val connection: Connection,
        val name: String,
        val path: RemotePath,
        val size: Long?,
        val retryId: String? = null,
    )

    private fun connectionKey(host: HostProfile, username: String): String =
        listOf(host.hostname, host.port.toString(), username).joinToString("\u0000")

    private data class DocumentMetadata(
        val name: String,
        val sizeBytes: Long?,
    )

    private companion object {
        const val HOST_KEY_PROMPT_TIMEOUT_MS = 120_000L
        const val TRANSFER_REFRESH_DEBOUNCE_MS = 250L
    }
}
