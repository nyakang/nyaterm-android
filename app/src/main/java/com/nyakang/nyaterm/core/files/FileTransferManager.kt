package com.nyakang.nyaterm.core.files

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FileTransferDirection {
    UPLOAD,
    DOWNLOAD,
}

enum class FileTransferStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELED,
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
)

internal class FileTransferManager : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val _tasks = MutableStateFlow<List<FileTransferTask>>(emptyList())

    val tasks: StateFlow<List<FileTransferTask>> = _tasks.asStateFlow()

    fun enqueue(
        direction: FileTransferDirection,
        name: String,
        remotePath: RemotePath,
        totalBytes: Long?,
        transfer: suspend (onProgress: (Long) -> Unit) -> Unit,
    ): String {
        val id = UUID.randomUUID().toString()
        val task = FileTransferTask(
            id = id,
            direction = direction,
            name = name,
            remotePath = remotePath,
            totalBytes = totalBytes?.takeIf { it >= 0L },
        )
        _tasks.update { current -> current + task }

        val job = scope.launch(start = CoroutineStart.LAZY) {
            updateTask(id) { it.copy(status = FileTransferStatus.RUNNING) }
            var lastPublishedBytes = 0L
            var lastPublishedAt = 0L
            try {
                transfer { transferred ->
                    val now = System.nanoTime()
                    val shouldPublish =
                        transferred <= lastPublishedBytes ||
                            transferred - lastPublishedBytes >= PROGRESS_STEP_BYTES ||
                            now - lastPublishedAt >= PROGRESS_INTERVAL_NANOS ||
                            task.totalBytes?.let { transferred >= it } == true
                    if (shouldPublish) {
                        lastPublishedBytes = transferred
                        lastPublishedAt = now
                        updateTask(id) {
                            it.copy(
                                transferredBytes = transferred.coerceAtLeast(0L),
                                status = FileTransferStatus.RUNNING,
                            )
                        }
                    }
                }
                ensureActive()
                updateTask(id) {
                    it.copy(
                        transferredBytes = it.totalBytes?.coerceAtLeast(it.transferredBytes)
                            ?: it.transferredBytes,
                        status = FileTransferStatus.COMPLETED,
                        errorMessage = null,
                    )
                }
            } catch (error: CancellationException) {
                updateTask(id) {
                    it.copy(
                        status = FileTransferStatus.CANCELED,
                        errorMessage = null,
                    )
                }
                throw error
            } catch (error: Throwable) {
                updateTask(id) {
                    it.copy(
                        status = FileTransferStatus.FAILED,
                        errorMessage = error.message ?: error.javaClass.simpleName,
                    )
                }
            } finally {
                jobs.remove(id)
            }
        }
        jobs[id] = job
        job.start()
        return id
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
    }

    fun cancelActive() {
        jobs.values.forEach(Job::cancel)
    }

    fun clearFinished() {
        _tasks.update { current ->
            current.filter {
                it.status == FileTransferStatus.QUEUED ||
                    it.status == FileTransferStatus.RUNNING
            }
        }
    }

    override fun close() {
        jobs.clear()
        scope.cancel()
    }

    private fun updateTask(
        id: String,
        transform: (FileTransferTask) -> FileTransferTask,
    ) {
        _tasks.update { current ->
            current.map { task ->
                if (task.id == id) transform(task) else task
            }
        }
    }

    private companion object {
        const val PROGRESS_STEP_BYTES = 256L * 1024L
        const val PROGRESS_INTERVAL_NANOS = 100_000_000L
    }
}
