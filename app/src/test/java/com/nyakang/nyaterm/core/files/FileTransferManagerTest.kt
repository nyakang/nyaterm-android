package com.nyakang.nyaterm.core.files

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class FileTransferManagerTest {
    @Test
    fun cancelWaitsForUnderlyingIoAndLateProgressCannotResurrectTask(): Unit = runBlocking {
        val manager = FileTransferManager(maxConcurrentTransfers = 1)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val secondStarted = AtomicBoolean()
        try {
            val id = manager.enqueue(FileTransferDirection.DOWNLOAD, "first", RemotePath("/first"), 1024) { progress ->
                started.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                progress(512)
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val next = manager.enqueue(FileTransferDirection.UPLOAD, "second", RemotePath("/second"), null) {
                secondStarted.set(true)
            }
            manager.cancel(id)
            assertEquals(FileTransferStatus.CANCELING, manager.task(id).status)
            assertTrue(manager.task(id).status.isActive)
            assertNull(manager.retry(id))
            manager.clearFinished()
            assertEquals(FileTransferStatus.QUEUED, manager.task(next).status)
            assertFalse(secondStarted.get())
            release.countDown()
            manager.await { it.id == id && it.status == FileTransferStatus.CANCELED && it.retryAvailable }
            manager.await { it.id == next && it.status == FileTransferStatus.COMPLETED }
        } finally {
            release.countDown()
            manager.close()
        }
    }

    @Test
    fun queueLimitsIoAndQueuedCancellationRunsCleanupWithoutOpeningFiles(): Unit = runBlocking {
        val manager = FileTransferManager()
        val release = CompletableDeferred<Unit>()
        val running = CountDownLatch(2)
        val openedQueued = AtomicBoolean()
        val cleaned = AtomicInteger()
        try {
            repeat(2) { number ->
                manager.enqueue(FileTransferDirection.UPLOAD, "$number", RemotePath("/$number"), null) {
                    running.countDown()
                    release.await()
                }
            }
            assertTrue(running.await(5, TimeUnit.SECONDS))
            val queued = manager.enqueue(
                FileTransferDirection.DOWNLOAD, "queued", RemotePath("/queued"), null,
                onFailure = { cleaned.incrementAndGet() },
            ) { openedQueued.set(true) }
            assertEquals(FileTransferStatus.QUEUED, manager.task(queued).status)
            manager.cancel(queued)
            manager.await { it.id == queued && it.status == FileTransferStatus.CANCELED }
            assertFalse(openedQueued.get())
            assertEquals(1, cleaned.get())
        } finally {
            release.complete(Unit)
            manager.close()
        }
    }

    @Test
    fun progressHasTimeLimitAndCompletionKeepsActualUnknownSize(): Unit = runBlocking {
        val clock = AtomicLong()
        val manager = FileTransferManager(nanoTime = clock::get)
        val intermediate = AtomicLong(-1)
        val published = AtomicLong(-1)
        try {
            val id = manager.enqueue(FileTransferDirection.UPLOAD, "large", RemotePath("/large"), null) { progress ->
                repeat(1024) { progress((it + 1) * 256L * 1024L) }
                intermediate.set(manager.tasks.value.single().transferredBytes)
                clock.set(100_000_000)
                progress(300_000_000)
                published.set(manager.tasks.value.single().transferredBytes)
                progress(300_000_001)
            }
            val task = manager.await { it.id == id && it.status == FileTransferStatus.COMPLETED }
            assertEquals(0, intermediate.get())
            assertEquals(300_000_000, published.get())
            assertEquals(300_000_001, task.transferredBytes)
        } finally { manager.close() }
    }

    @Test
    fun completionDoesNotFabricateBytesFromStaleMetadata(): Unit = runBlocking {
        val manager = FileTransferManager()
        try {
            val id = manager.enqueue(FileTransferDirection.DOWNLOAD, "shrunk", RemotePath("/shrunk"), 100) { it(3) }
            assertEquals(3, manager.await { it.id == id && it.status == FileTransferStatus.COMPLETED }.transferredBytes)
        } finally { manager.close() }
    }

    @Test
    fun retryWaitsForMatchingConnectionAndExecutesReplacement(): Unit = runBlocking {
        val manager = FileTransferManager()
        val connected = AtomicBoolean(false)
        val discarded = AtomicInteger()
        try {
            val id = manager.enqueue(
                FileTransferDirection.DOWNLOAD, "retry", RemotePath("/retry"), 4,
                retryNeedsDestination = true, canRetry = connected::get,
                onDiscard = { discarded.incrementAndGet() },
            ) { error("connection lost") }
            manager.await { it.id == id && it.status == FileTransferStatus.FAILED }
            assertNull(manager.retry(id))
            connected.set(true)
            manager.refreshRetryAvailability()
            manager.await { it.id == id && it.retryAvailable }
            assertNull(manager.retry(id)) // A fresh save-picker URI is mandatory.
            val replacement = FileTransferOperation(transfer = { it(4) })
            val newId = manager.retry(id, replacement)!!
            manager.await { it.id == newId && it.status == FileTransferStatus.COMPLETED }
            assertEquals(1, discarded.get())
            assertEquals(listOf(newId), manager.tasks.value.map { it.id })
        } finally { manager.close() }
    }

    @Test
    fun cleanupKeepsTaskActiveAndReportsProviderFailure(): Unit = runBlocking {
        val manager = FileTransferManager()
        val cleanupStarted = CompletableDeferred<Unit>()
        val finishCleanup = CompletableDeferred<Unit>()
        try {
            val id = manager.enqueue(
                FileTransferDirection.DOWNLOAD, "cleanup", RemotePath("/cleanup"), null,
                onFailure = {
                    cleanupStarted.complete(Unit)
                    finishCleanup.await()
                    error("provider refused deletion")
                },
            ) { error("network failed") }
            withTimeout(3000) { cleanupStarted.await() }
            assertTrue(manager.task(id).status.isActive)
            assertNull(manager.retry(id))
            finishCleanup.complete(Unit)
            val task = manager.await { it.id == id && it.status == FileTransferStatus.FAILED }
            assertTrue(task.errorMessage!!.contains("network failed"))
            assertTrue(task.errorMessage.contains("provider refused deletion"))
        } finally { finishCleanup.complete(Unit); manager.close() }
    }

    @Test
    fun historyEvictionAndClearReleaseRetryResources(): Unit = runBlocking {
        val manager = FileTransferManager(maxFinishedTasks = 2)
        val discarded = AtomicInteger()
        try {
            repeat(4) { number ->
                val id = manager.enqueue(
                    FileTransferDirection.UPLOAD, "$number", RemotePath("/$number"), null,
                    onDiscard = { discarded.incrementAndGet() },
                ) { error("failure") }
                manager.await { it.id == id && it.retryAvailable }
            }
            // Retry availability is published before the completion callback trims history.
            withTimeout(5000) { manager.tasks.first { it.size == 2 } }
            assertEquals(2, manager.tasks.value.size)
            assertEquals(2, discarded.get())
            manager.clearFinished()
            assertTrue(manager.tasks.value.isEmpty())
            assertEquals(4, discarded.get())
        } finally { manager.close() }
    }

    private fun FileTransferManager.task(id: String) = tasks.value.single { it.id == id }

    private suspend fun FileTransferManager.await(predicate: (FileTransferTask) -> Boolean): FileTransferTask =
        withTimeout(5000) { tasks.first { tasks -> tasks.any(predicate) }.first(predicate) }
}
