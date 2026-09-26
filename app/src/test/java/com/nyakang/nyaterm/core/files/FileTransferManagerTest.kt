package com.nyakang.nyaterm.core.files

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTransferManagerTest {
    @Test
    fun cancel_publishesCanceledImmediately_andLateProgressCannotResurrectTask() {
        val manager = FileTransferManager()
        val started = CountDownLatch(1)
        val releaseTransfer = CountDownLatch(1)
        val lateProgressPublished = CountDownLatch(1)

        try {
            val id = manager.enqueue(
                direction = FileTransferDirection.DOWNLOAD,
                name = "archive.tar",
                remotePath = RemotePath("/tmp/archive.tar"),
                totalBytes = 1_024L,
            ) { onProgress ->
                started.countDown()
                check(releaseTransfer.await(5, TimeUnit.SECONDS)) {
                    "Timed out waiting for cancellation assertion"
                }
                onProgress(512L)
                lateProgressPublished.countDown()
            }

            assertTrue(started.await(5, TimeUnit.SECONDS))

            manager.cancel(id)

            assertEquals(
                FileTransferStatus.CANCELED,
                manager.tasks.value.single { it.id == id }.status,
            )

            releaseTransfer.countDown()
            assertTrue(lateProgressPublished.await(5, TimeUnit.SECONDS))
            assertEquals(
                FileTransferStatus.CANCELED,
                manager.tasks.value.single { it.id == id }.status,
            )
        } finally {
            releaseTransfer.countDown()
            manager.close()
        }
    }
}
