package com.nyakang.nyaterm.core.workspace

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryQueueTest {
    @Test
    fun canceledScreenDoesNotCancelLoadingOrLoseFollowingChanges() = runTest {
        val queue = RepositoryQueue(backgroundScope)
        val releaseLoad = CompletableDeferred<Unit>()
        var loaded = false
        val load = queue.submit {
            releaseLoad.await()
            loaded = true
        }
        val screen = launch { load.await() }
        runCurrent()
        screen.cancelAndJoin()
        val nextScreen = async { load.await() }
        releaseLoad.complete(Unit)
        nextScreen.await()
        assertTrue(loaded)
    }

    @Test
    fun delayedOlderWriteCannotOverwriteNewerMutation() = runTest {
        val queue = RepositoryQueue(backgroundScope)
        val releaseFirst = CompletableDeferred<Unit>()
        var persisted = emptyList<String>()
        val first = queue.submit {
            releaseFirst.await()
            persisted = persisted + "a"
        }
        val second = queue.submit { persisted = persisted + "b" }
        runCurrent()
        assertFalse(second.isCompleted)
        releaseFirst.complete(Unit)
        first.await()
        second.await()
        assertEquals(listOf("a", "b"), persisted)
    }

    @Test
    fun failureCanBeRetriedAndDoesNotPoisonTheQueue() = runTest {
        val queue = RepositoryQueue(backgroundScope)
        val failed = queue.submit<Unit> { error("disk unavailable") }
        assertTrue(runCatching { failed.await() }.isFailure)
        assertEquals(42, queue.submit { 42 }.await())
    }
}
