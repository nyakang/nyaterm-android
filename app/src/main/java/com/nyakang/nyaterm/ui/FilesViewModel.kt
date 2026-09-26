package com.nyakang.nyaterm.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.files.FileTransferDirection
import com.nyakang.nyaterm.core.files.FileTransferManager
import com.nyakang.nyaterm.core.files.FileTransferTask
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.files.RemoteFileSystem
import com.nyakang.nyaterm.core.files.RemotePath
import com.nyakang.nyaterm.core.files.SftpRemoteFileSystem
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.service.FileTransferService
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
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

class FilesViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val _state = MutableStateFlow(FilesUiState())
    val state: StateFlow<FilesUiState> = _state.asStateFlow()
    private val transferManager = (application as NyaTermApplication).fileTransferManager
    val transfers: StateFlow<List<FileTransferTask>> = transferManager.tasks

    private var fileSystem: RemoteFileSystem? = null
    private var connectionJob: Job? = null
    private var navigationJob: Job? = null
    private val pendingHostKeyResponse = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private val transferRefreshJob = AtomicReference<Job?>(null)

    fun connect(
        host: HostProfile,
        identity: ResolvedSshIdentity,
        initialPath: RemotePath? = null,
        linkedSessionId: String? = null,
    ) {
        connectionJob?.cancel()
        navigationJob?.cancel()
        transferRefreshJob.getAndSet(null)?.cancel()
        closeFileSystem()
        _state.value = FilesUiState(
            status = FilesConnectionStatus.CONNECTING,
            host = host,
            linkedSessionId = linkedSessionId,
        )

        connectionJob = viewModelScope.launch {
            var connectedFileSystem: RemoteFileSystem? = null
            try {
                connectedFileSystem = SftpRemoteFileSystem.connect(
                    context = appContext,
                    host = host,
                    identity = identity,
                    onHostKeyVerification = ::requestHostKeyVerification,
                )
                val home = connectedFileSystem.home()
                var openedPath = initialPath ?: home
                val entries = try {
                    connectedFileSystem.list(openedPath)
                } catch (error: Throwable) {
                    if (openedPath == home) throw error
                    openedPath = home
                    connectedFileSystem.list(home)
                }
                fileSystem = connectedFileSystem
                _state.value = FilesUiState(
                    status = FilesConnectionStatus.CONNECTED,
                    host = host,
                    linkedSessionId = linkedSessionId,
                    linkedSessionDirectory = initialPath?.takeIf { it == openedPath },
                    homePath = home,
                    currentPath = openedPath,
                    entries = entries,
                )
            } catch (error: CancellationException) {
                connectedFileSystem?.close()
                throw error
            } catch (error: Throwable) {
                connectedFileSystem?.close()
                if (_state.value.host == host) {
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
        connectionJob?.cancel()
        navigationJob?.cancel()
        transferManager.cancelActive()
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

    fun refresh() {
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

    fun delete(entry: RemoteFileEntry) {
        mutateCurrentDirectory {
            delete(entry.path)
        }
    }

    fun upload(uris: List<Uri>) {
        val fs = fileSystem ?: return
        val targetDirectory = _state.value.currentPath ?: return
        uris.forEach { uri ->
            val metadata = queryDocumentMetadata(uri)
            val name = runCatching { validateName(metadata.name) }
                .getOrElse { error ->
                    _state.update {
                        it.copy(errorMessage = error.message ?: error.javaClass.simpleName)
                    }
                    return@forEach
                }
            val target = targetDirectory.child(name)
            transferManager.enqueue(
                direction = FileTransferDirection.UPLOAD,
                name = name,
                remotePath = target,
                totalBytes = metadata.sizeBytes,
            ) { onProgress ->
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected document")
                input.use {
                    fs.upload(
                        source = it,
                        destination = target,
                        totalBytes = metadata.sizeBytes,
                        onProgress = onProgress,
                    )
                }
                scheduleDirectoryRefreshAfterTransfer(fs, targetDirectory)
            }
            FileTransferService.ensureRunning(appContext)
        }
    }

    fun download(entry: RemoteFileEntry, destination: Uri) {
        if (entry.isDirectory) return
        val fs = fileSystem ?: return
        transferManager.enqueue(
            direction = FileTransferDirection.DOWNLOAD,
            name = entry.name,
            remotePath = entry.path,
            totalBytes = entry.sizeBytes,
        ) { onProgress ->
            val output = appContext.contentResolver.openOutputStream(destination, "w")
                ?: throw IllegalStateException("Unable to open destination document")
            output.use {
                fs.download(
                    source = entry.path,
                    destination = it,
                    totalBytes = entry.sizeBytes,
                    onProgress = onProgress,
                )
            }
        }
        FileTransferService.ensureRunning(appContext)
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

    override fun onCleared() {
        pendingHostKeyResponse.getAndSet(null)?.complete(false)
        transferRefreshJob.getAndSet(null)?.cancel()
        closeFileSystem()
        super.onCleared()
    }

    private fun navigateTo(
        target: RemotePath,
        pushCurrent: Boolean,
        nextBackStack: List<RemotePath>? = null,
    ) {
        val fs = fileSystem ?: return
        val before = _state.value
        navigationJob?.cancel()
        navigationJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingDirectory = true, errorMessage = null) }
            try {
                val entries = fs.list(target)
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
            } catch (error: Throwable) {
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
        viewModelScope.launch {
            _state.update { it.copy(isOperationInProgress = true, errorMessage = null) }
            try {
                fs.operation()
                val path = _state.value.currentPath ?: return@launch
                val entries = fs.list(path)
                _state.update {
                    it.copy(
                        entries = entries,
                        isOperationInProgress = false,
                    )
                }
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        isOperationInProgress = false,
                        errorMessage = error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }

    private fun scheduleDirectoryRefreshAfterTransfer(
        fs: RemoteFileSystem,
        directory: RemotePath,
    ) {
        val job = viewModelScope.launch {
            delay(TRANSFER_REFRESH_DEBOUNCE_MS)
            val entries = runCatching { fs.list(directory) }.getOrNull() ?: return@launch
            _state.update { current ->
                if (current.currentPath == directory) {
                    current.copy(entries = entries)
                } else {
                    current
                }
            }
        }
        transferRefreshJob.getAndSet(job)?.cancel()
    }

    private fun queryDocumentMetadata(uri: Uri): DocumentMetadata {
        var displayName: String? = null
        var size: Long? = null
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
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
            pendingHostKeyResponse.compareAndSet(response, null)
            _state.update { it.copy(hostKeyVerification = null) }
        }
    }

    private fun closeFileSystem() {
        val current = fileSystem
        fileSystem = null
        current?.close()
    }

    private data class DocumentMetadata(
        val name: String,
        val sizeBytes: Long?,
    )

    private companion object {
        const val HOST_KEY_PROMPT_TIMEOUT_MS = 120_000L
        const val TRANSFER_REFRESH_DEBOUNCE_MS = 250L
    }
}
