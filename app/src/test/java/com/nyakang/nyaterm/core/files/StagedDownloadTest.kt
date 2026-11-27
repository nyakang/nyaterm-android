package com.nyakang.nyaterm.core.files

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StagedDownloadTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun networkFailureNeverOpensDestinationAndRemovesStagingFile() = runBlocking {
        val opened = AtomicBoolean()
        val deleted = AtomicBoolean()
        val operation = stagedDownload(
            folder.root,
            openDestination = { opened.set(true); ByteArrayOutputStream() },
            deleteDestination = { deleted.set(true) },
        ) { output, _ -> output.write(byteArrayOf(1, 2)); throw IOException("network failed") }
        assertTrue(runCatching { operation.transfer {} }.isFailure)
        operation.onFailure()
        assertFalse(opened.get())
        assertTrue(deleted.get())
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun onlyCompleteContentsAreCopiedToTruncatingDestination() = runBlocking {
        val destination = folder.newFile("destination")
        destination.writeText("old data that is longer")
        val cache = folder.newFolder("cache")
        var received = false
        val operation = stagedDownload(cache, {
            check(received)
            destination.outputStream()
        }, { destination.delete() }) { output, progress ->
            output.write("new".toByteArray())
            progress(3)
            received = true
        }
        operation.transfer {}
        assertEquals("new", destination.readText())
        assertEquals(0, cache.listFiles()!!.size)
    }

    @Test
    fun destinationWriteFailureIsCleanedUp() = runBlocking {
        val deleted = AtomicBoolean()
        val closed = AtomicBoolean()
        val operation = stagedDownload(folder.root, {
            object : OutputStream() {
                override fun write(b: Int) { throw IOException("provider write failed") }
                override fun close() { closed.set(true) }
            }
        }, { deleted.set(true) }) { output, _ -> output.write(byteArrayOf(1)) }
        assertTrue(runCatching { operation.transfer {} }.isFailure)
        operation.onFailure()
        assertTrue(closed.get())
        assertTrue(deleted.get())
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun cancelClosesBlockingResourceAndWaitsForClose() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val closed = CompletableDeferred<Unit>()
        val resource = AutoCloseable { closed.complete(Unit) }
        val job = async {
            resource.useForTransfer {
                entered.complete(Unit)
                awaitCancellation()
            }
        }
        entered.await()
        job.cancelAndJoin()
        withTimeout(1000) { closed.await() }
    }
}
