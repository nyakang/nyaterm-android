package com.nyakang.nyaterm.core.files

import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

/** The destination is a new document created by the save picker, owned by this operation. */
internal fun stagedDownload(
    cacheDirectory: File,
    openDestination: () -> OutputStream,
    deleteDestination: () -> Unit,
    prepare: suspend () -> Unit = {},
    onDiscard: () -> Unit = {},
    receive: suspend (OutputStream, (Long) -> Unit) -> Unit,
): FileTransferOperation = FileTransferOperation(
    onFailure = { runInterruptible { deleteDestination() } },
    onDiscard = onDiscard,
    transfer = { progress ->
        prepare()
        check(cacheDirectory.isDirectory || cacheDirectory.mkdirs()) { "Unable to create download cache" }
        val temporary = File.createTempFile("download-", ".part", cacheDirectory)
        try {
            temporary.outputStream().useForTransfer { receive(it, progress) }
            val context = currentCoroutineContext()
            context.ensureActive()
            progress.finalizing()
            // Only touch the final document after receiving the entire remote file.
            runInterruptible { openDestination() }.useForTransfer { output ->
                temporary.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        context.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        runInterruptible { output.write(buffer, 0, count) }
                    }
                    output.flush()
                }
            }
        } finally {
            temporary.delete()
        }
    },
)
