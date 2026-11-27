package com.nyakang.nyaterm.core.workspace

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** FIFO operations belong to the repository, not to the screen awaiting their result. */
internal class RepositoryQueue(scope: CoroutineScope) {
    private class Request(val run: suspend () -> Unit, val fail: (Throwable) -> Unit)

    private val operations = Channel<Request>(Channel.UNLIMITED)

    init {
        scope
            .launch {
                for (operation in operations) operation.run()
            }
            .invokeOnCompletion { cause ->
                val error = cause ?: IllegalStateException("Repository closed")
                operations.close(error)
                while (true) (operations.tryReceive().getOrNull() ?: break).fail(error)
            }
    }

    fun <T> submit(operation: suspend () -> T): Deferred<T> {
        val result = CompletableDeferred<T>()
        val request =
            Request(
                run = {
                    try {
                        result.complete(operation())
                    } catch (error: Throwable) {
                        result.completeExceptionally(error)
                    }
                },
                fail = { result.completeExceptionally(it) },
            )
        val sent = operations.trySend(request)
        if (sent.isFailure)
            request.fail(sent.exceptionOrNull() ?: IllegalStateException("Repository closed"))
        return result
    }
}
