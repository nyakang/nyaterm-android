package com.nyakang.nyaterm.core.files

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Close blocking I/O on cancellation, and wait for that close before releasing the task. */
internal suspend fun <T : AutoCloseable, R> T.useForTransfer(block: suspend (T) -> R): R = coroutineScope {
    val resource = this@useForTransfer
    val closer = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { resource.close() }
        }
    }
    try {
        block(resource)
    } finally {
        withContext(NonCancellable) { closer.cancelAndJoin() }
    }
}
