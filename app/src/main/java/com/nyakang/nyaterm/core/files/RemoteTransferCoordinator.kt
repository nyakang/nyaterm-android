package com.nyakang.nyaterm.core.files

import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.nyakang.nyaterm.R
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

internal data class FilesConnection(
    val key: String,
    val label: String,
    val username: String,
    val fileSystem: RemoteFileSystem,
)

internal class RemoteTransferCoordinator(
    private val appContext: android.content.Context,
    private val workspaceScope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val transferManager: FileTransferManager,
    private val currentConnection: () -> FilesConnection?,
    private val handleConnectionFailure: (RemoteFileSystem) -> Unit,
    private val scheduleDirectoryRefreshAfterTransfer: (RemoteFileSystem, RemotePath) -> Unit,
    private val startTransferService: () -> Unit,
) {
    private val connection
        get() = currentConnection()

    private val fileSystem
        get() = connection?.fileSystem

    val transfers = transferManager.tasks

    fun clearPendingPickers() {
        pendingUpload = null
        pendingDownload = null
    }

    private val uriPermissions = mutableMapOf<Pair<Uri, Int>, Int>()
    private val downloadCache = File(appContext.cacheDir, "file-transfers")
    private val cacheReady =
        workspaceScope.launch(Dispatchers.IO) {
            // A new workspace is created only once per process; these are abandoned staging files.
            downloadCache
                .listFiles()
                ?.filter { it.name.startsWith("download-") && it.extension == "part" }
                ?.forEach { it.delete() }
        }

    private var pendingDownload: PendingDownload? = null
    private var pendingUpload: Pair<RemoteFileSystem, RemotePath>? = null

    val hasActiveTransfers: Boolean
        get() = transfers.value.any { it.status.isActive }

    fun prepareDownload(entry: RemoteFileEntry) {
        pendingDownload = connection?.let {
            PendingDownload(it, entry.name, entry.path, entry.sizeBytes)
        }
    }

    fun finishDownload(destination: Uri?) {
        val pending = pendingDownload
        pendingDownload = null
        if (destination == null) return
        if (pending == null || pending.connection !== connection) {
            discardPickedDocument(destination)
            _state.update {
                it.copy(errorMessage = appContext.getString(R.string.files_picker_expired))
            }
            return
        }
        val key = pending.connection.key
        val operation = downloadOperation(key, pending.path, pending.size, destination)
        val id =
            if (pending.retryId != null) {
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

    fun upload(uris: List<Uri>) {
        val pending = pendingUpload
        pendingUpload = null
        if (uris.isEmpty()) return
        val binding = connection
        if (pending == null || pending.first !== binding?.fileSystem) {
            _state.update {
                it.copy(errorMessage = appContext.getString(R.string.files_picker_expired))
            }
            return
        }
        val targetDirectory = pending.second
        val key = binding.key
        val label = binding.label
        for (uri in uris) {
            val provisionalName =
                uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "upload"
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
                    AutoCloseable { signal.cancel() }
                        .useForTransfer {
                            val metadata = runInterruptible { queryDocumentMetadata(uri, signal) }
                            val name = validateRemoteFileName(metadata.name)
                            val target = targetDirectory.child(name)
                            progress.metadata(name, target, metadata.sizeBytes)
                            val descriptor = runInterruptible {
                                appContext.contentResolver.openAssetFileDescriptor(uri, "r", signal)
                                    ?: throw IOException("Unable to open selected document")
                            }
                            descriptor.useForTransfer { asset ->
                                asset.createInputStream().useForTransfer { input ->
                                    fs.upload(input, target, metadata.sizeBytes, progress)
                                }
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
            _state.update {
                it.copy(errorMessage = appContext.getString(R.string.files_retry_reconnect))
            }
            return null
        }
        if (task.direction == FileTransferDirection.DOWNLOAD) {
            pendingDownload =
                PendingDownload(binding, task.name, task.remotePath, task.totalBytes, task.id)
            return task.name
        }
        transferManager.retry(id)?.let { ensureTransferService() }
        return null
    }

    fun cancelAllTransfers() {
        transferManager.cancelActive()
    }

    private fun downloadOperation(
        key: String,
        path: RemotePath,
        size: Long?,
        destination: Uri,
    ): FileTransferOperation {
        val releasePermission =
            retainUriPermission(destination, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val cleanup = {
            try {
                deletePickedDocument(destination)
            } finally {
                releasePermission()
            }
        }
        return FileTransferOperation(
            transfer = { progress ->
                val signal = CancellationSignal()
                AutoCloseable { signal.cancel() }
                    .useForTransfer {
                        stagedDownload(
                                cacheDirectory = downloadCache,
                                openDestination = {
                                    val asset =
                                        appContext.contentResolver.openAssetFileDescriptor(
                                            destination,
                                            "wt",
                                            signal,
                                        )
                                            ?: throw IOException(
                                                "Unable to open destination document"
                                            )
                                    try {
                                        asset.createOutputStream()
                                    } catch (error: Exception) {
                                        asset.close()
                                        throw error
                                    }
                                },
                                deleteDestination = cleanup,
                                prepare = { cacheReady.join() },
                                receive = { output, onProgress ->
                                    withTransferConnection(key) { fs ->
                                        fs.download(path, output, size, onProgress)
                                    }
                                },
                            )
                            .transfer(progress)
                    }
            },
            onFailure = { runInterruptible { cleanup() } },
            onDiscard = releasePermission,
        )
    }

    private fun canUseConnection(key: String): Boolean =
        connection?.let { it.key == key && it.fileSystem.isConnected } == true

    private suspend fun withTransferConnection(
        key: String,
        action: suspend (RemoteFileSystem) -> Unit,
    ) {
        val binding =
            connection?.takeIf { it.key == key }
                ?: error(appContext.getString(R.string.files_retry_reconnect))
        try {
            check(binding.fileSystem.isConnected) {
                appContext.getString(R.string.files_retry_reconnect)
            }
            action(binding.fileSystem)
        } finally {
            if (!binding.fileSystem.isConnected)
                workspaceScope.launch { handleConnectionFailure(binding.fileSystem) }
        }
    }

    private fun retainUriPermission(uri: Uri, flags: Int): () -> Unit {
        val key = uri to flags
        if (uriPermissions.getOrDefault(key, 0) == 0) {
            if (
                runCatching { appContext.contentResolver.takePersistableUriPermission(uri, flags) }
                    .isFailure
            )
                return {}
        }
        uriPermissions[key] = uriPermissions.getOrDefault(key, 0) + 1
        val released = AtomicBoolean(false)
        return {
            if (released.compareAndSet(false, true))
                workspaceScope.launch {
                    val remaining = uriPermissions.getOrDefault(key, 1) - 1
                    if (remaining > 0) uriPermissions[key] = remaining
                    else {
                        uriPermissions.remove(key)
                        runCatching {
                            appContext.contentResolver.releasePersistableUriPermission(uri, flags)
                        }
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
            runCatching { deletePickedDocument(uri) }
                .onFailure { error ->
                    _state.update { it.copy(errorMessage = error.message) }
                }
        }
    }

    private fun ensureTransferService() {
        try {
            startTransferService()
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

    private fun queryDocumentMetadata(uri: Uri, signal: CancellationSignal): DocumentMetadata {
        var displayName: String? = null
        var size: Long? = null
        appContext.contentResolver
            .query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
                signal,
            )
            ?.use { cursor ->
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
        val fallbackName =
            uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank) ?: "upload"
        return DocumentMetadata(
            name = displayName?.takeIf(String::isNotBlank) ?: fallbackName,
            sizeBytes = size?.takeIf { it >= 0L },
        )
    }

    private data class PendingDownload(
        val connection: FilesConnection,
        val name: String,
        val path: RemotePath,
        val size: Long?,
        val retryId: String? = null,
    )

    private data class DocumentMetadata(
        val name: String,
        val sizeBytes: Long?,
    )
}
