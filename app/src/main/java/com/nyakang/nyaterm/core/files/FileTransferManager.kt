package com.nyakang.nyaterm.core.files

import com.nyakang.nyaterm.core.diagnostics.*

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class FileTransferDirection {
    UPLOAD,
    DOWNLOAD,
}

enum class FileTransferStatus {
    QUEUED,
    RUNNING,
    FINALIZING,
    CANCELING,
    COMPLETED,
    FAILED,
    CANCELED;

    val isActive: Boolean
        get() = this == QUEUED || this == RUNNING || this == FINALIZING || this == CANCELING
}

data class FileTransferTask(
    val id: String,
    val direction: FileTransferDirection,
    val name: String,
    val remotePath: RemotePath,
    val totalBytes: Long? = null,
    val transferredBytes: Long = 0L,
    val status: FileTransferStatus = FileTransferStatus.QUEUED,
    val errorMessage: String? = null,
    val retryAvailable: Boolean = false,
    val connectionKey: String? = null,
    val hostLabel: String? = null,
    val retryNeedsDestination: Boolean = false,
    val bytesPerSecond: Long = 0,
)

fun interface FileTransferProgress : (Long) -> Unit {
    override fun invoke(bytes: Long)

    fun metadata(name: String, path: RemotePath, totalBytes: Long?) {}

    fun finalizing() {}
}

/** Cleanup also runs when a queued task is canceled before opening any streams. */
data class FileTransferOperation(
    val transfer: suspend (onProgress: FileTransferProgress) -> Unit,
    val onFailure: suspend () -> Unit = {},
    val onDiscard: () -> Unit = {},
)

class FileTransferManager(
    maxConcurrentTransfers: Int = 2,
    private val nanoTime: () -> Long = System::nanoTime,
    private val maxFinishedTasks: Int = 100,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = Semaphore(maxConcurrentTransfers)
    private val lock = Any()
    private val requests = mutableMapOf<String, Request>()
    private val jobs = mutableMapOf<String, Job>()
    private val _tasks = MutableStateFlow<List<FileTransferTask>>(emptyList())
    val tasks: StateFlow<List<FileTransferTask>> = _tasks.asStateFlow()

    init {
        require(maxFinishedTasks >= 0)
    }

    fun enqueue(
        direction: FileTransferDirection,
        name: String,
        remotePath: RemotePath,
        totalBytes: Long?,
        connectionKey: String? = null,
        hostLabel: String? = null,
        retryNeedsDestination: Boolean = false,
        canRetry: () -> Boolean = { true },
        onFailure: suspend () -> Unit = {},
        onDiscard: () -> Unit = {},
        transfer: suspend (onProgress: FileTransferProgress) -> Unit,
    ): String =
        synchronized(lock) {
            enqueueLocked(
                Request(
                    task =
                        FileTransferTask(
                            id = "",
                            direction = direction,
                            name = name,
                            remotePath = remotePath,
                            totalBytes = totalBytes?.takeIf { it >= 0 },
                            connectionKey = connectionKey,
                            hostLabel = hostLabel,
                            retryNeedsDestination = retryNeedsDestination,
                        ),
                    canRetry = canRetry,
                    operation = FileTransferOperation(transfer, onFailure, onDiscard),
                )
            )
        }

    private fun enqueueLocked(request: Request): String {
        scope.ensureActive()
        val id = UUID.randomUUID().toString()
        val queuedAt = System.nanoTime()
        Diagnostics.record(DiagnosticEvent.TRANSFER_QUEUED, id,
            fields = mapOf(DiagnosticField.DIRECTION to request.task.direction.ordinal.toLong()))
        val ready = CompletableDeferred<Unit>()
        requests[id] = request
        // Enter try/finally synchronously: even cancellation before dispatch must run cleanup.
        val job =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                var actualBytes = 0L
                var outcome = FileTransferStatus.CANCELED
                var failure: String? = null
                try {
                    ready.await()
                    slots.withPermit {
                        ensureActive()
                        updateTask(id) {
                            if (it.status == FileTransferStatus.QUEUED)
                                it.copy(status = FileTransferStatus.RUNNING)
                            else it
                        }
                        Diagnostics.record(DiagnosticEvent.TRANSFER_STARTED, id)
                        val startedAt = nanoTime()
                        var lastPublishedAt = startedAt
                        request.operation.transfer(
                            object : FileTransferProgress {
                                override fun invoke(bytes: Long) {
                                    actualBytes = maxOf(actualBytes, bytes)
                                    val now = nanoTime()
                                    if (now - lastPublishedAt >= PROGRESS_INTERVAL_NANOS) {
                                        lastPublishedAt = now
                                        updateTask(id) {
                                            if (it.status == FileTransferStatus.RUNNING)
                                                it.copy(
                                                    transferredBytes = actualBytes,
                                                    bytesPerSecond =
                                                        (actualBytes.toDouble() * 1_000_000_000 /
                                                                (now - startedAt).coerceAtLeast(1))
                                                            .toLong(),
                                                )
                                            else it
                                        }
                                    }
                                }

                                override fun metadata(
                                    name: String,
                                    path: RemotePath,
                                    totalBytes: Long?,
                                ) {
                                    updateTask(id) {
                                        it.copy(
                                            name = name,
                                            remotePath = path,
                                            totalBytes = totalBytes?.takeIf { size -> size >= 0 },
                                        )
                                    }
                                }

                                override fun finalizing() {
                                    updateTask(id) {
                                        if (it.status == FileTransferStatus.RUNNING) {
                                            it.copy(
                                                status = FileTransferStatus.FINALIZING,
                                                transferredBytes = actualBytes,
                                            )
                                        } else it
                                    }
                                }
                            }
                        )
                        ensureActive()
                        outcome = FileTransferStatus.COMPLETED
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (coroutineContext[Job]?.isActive == true) {
                        outcome = FileTransferStatus.FAILED
                        Diagnostics.record(DiagnosticEvent.TRANSFER_FAILED, id, error)
                        failure = error.message ?: error.javaClass.simpleName
                    }
                } finally {
                    if (outcome != FileTransferStatus.COMPLETED) {
                        withContext(NonCancellable) {
                            try {
                                request.operation.onFailure()
                            } catch (error: Exception) {
                                Diagnostics.record(DiagnosticEvent.TRANSFER_CLEANUP_FAILED, id, error)
                                failure =
                                    listOfNotNull(
                                            failure,
                                            error.message ?: error.javaClass.simpleName,
                                        )
                                        .joinToString("\n")
                            }
                        }
                    }
                    Diagnostics.record(
                        if (outcome == FileTransferStatus.CANCELED) DiagnosticEvent.TRANSFER_CANCELED
                        else DiagnosticEvent.TRANSFER_FINISHED,
                        id, fields = Diagnostics.elapsedSince(queuedAt) + mapOf(
                            DiagnosticField.BYTES to actualBytes, DiagnosticField.STATUS to outcome.ordinal.toLong(),
                        ),
                    )
                    updateTask(id) {
                        it.copy(
                            status = outcome,
                            transferredBytes = actualBytes,
                            totalBytes =
                                if (outcome == FileTransferStatus.COMPLETED) actualBytes
                                else it.totalBytes,
                            errorMessage = failure,
                        )
                    }
                }
            }
        jobs[id] = job
        _tasks.value = _tasks.value + request.task.copy(id = id)
        job.invokeOnCompletion {
            synchronized(lock) {
                jobs.remove(id)
                val task = _tasks.value.firstOrNull { it.id == id }
                if (task == null || task.status == FileTransferStatus.COMPLETED)
                    discardRequestLocked(id)
                refreshRetryAvailabilityLocked()
                trimHistoryLocked()
            }
        }
        ready.complete(Unit)
        return id
    }

    fun retry(id: String, replacement: FileTransferOperation? = null): String? =
        synchronized(lock) {
            val task = _tasks.value.firstOrNull { it.id == id } ?: return null
            val request = requests[id] ?: return null
            if (jobs.containsKey(id) || !task.retryAvailable || !request.canRetry()) return null
            if (task.retryNeedsDestination && replacement == null) return null
            Diagnostics.record(DiagnosticEvent.TRANSFER_RETRIED, id)
            val newId = enqueueLocked(request.copy(operation = replacement ?: request.operation))
            if (replacement != null) discardRequestLocked(id) else requests.remove(id)
            _tasks.value = _tasks.value.filterNot { it.id == id }
            newId
        }

    fun refreshRetryAvailability() = synchronized(lock) { refreshRetryAvailabilityLocked() }

    private fun refreshRetryAvailabilityLocked() {
        _tasks.value =
            _tasks.value.map { task ->
                val retryable =
                    (task.status == FileTransferStatus.FAILED ||
                        task.status == FileTransferStatus.CANCELED) &&
                        !jobs.containsKey(task.id) &&
                        requests[task.id]?.canRetry?.invoke() == true
                if (task.retryAvailable == retryable) task
                else task.copy(retryAvailable = retryable)
            }
    }

    fun cancel(id: String): Unit =
        synchronized(lock) {
            val task = _tasks.value.firstOrNull { it.id == id } ?: return
            if (!task.status.isActive || task.status == FileTransferStatus.CANCELING) return
            updateTask(id) {
                it.copy(status = FileTransferStatus.CANCELING, retryAvailable = false)
            }
            jobs[id]?.cancel()
        }

    fun cancelActive() =
        synchronized(lock) {
            _tasks.value.filter { it.status.isActive }.forEach { cancel(it.id) }
        }

    fun clearFinished() =
        synchronized(lock) {
            val ids =
                _tasks.value
                    .filter { !it.status.isActive && !jobs.containsKey(it.id) }
                    .map { it.id }
                    .toSet()
            ids.forEach(::discardRequestLocked)
            _tasks.value = _tasks.value.filterNot { it.id in ids }
        }

    override fun close() {
        cancelActive()
        scope.cancel()
    }

    private fun trimHistoryLocked() {
        val finished = _tasks.value.filter { !it.status.isActive && !jobs.containsKey(it.id) }
        val ids =
            finished.take((finished.size - maxFinishedTasks).coerceAtLeast(0)).map { it.id }.toSet()
        ids.forEach(::discardRequestLocked)
        if (ids.isNotEmpty()) _tasks.value = _tasks.value.filterNot { it.id in ids }
    }

    private fun updateTask(id: String, transform: (FileTransferTask) -> FileTransferTask) =
        synchronized(lock) {
            val current = _tasks.value
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                val updated = transform(current[index])
                if (updated != current[index])
                    _tasks.value = current.toMutableList().also { it[index] = updated }
            }
        }

    private fun discardRequestLocked(id: String) {
        requests.remove(id)?.operation?.onDiscard?.invoke()
    }

    private data class Request(
        val task: FileTransferTask,
        val canRetry: () -> Boolean,
        val operation: FileTransferOperation,
    )

    private companion object {
        const val PROGRESS_INTERVAL_NANOS = 100_000_000L
    }
}
