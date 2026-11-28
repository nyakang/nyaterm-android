package com.nyakang.nyaterm.core.terminal

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class TerminalOutboundQueueTest {
    @Test fun payloadIsCopiedAndBudgetIncludesInFlightWrite() = runTest {
        val queue = TerminalOutboundQueue(maxBytes = 4, maxPending = 2)
        val source = byteArrayOf(1, 2, 3)
        assertEquals(TerminalOutboundQueue.Admission.ACCEPTED, queue.offer(source))
        source.fill(9)
        val writer = launch(start = CoroutineStart.UNDISPATCHED) {
            queue.consume {
                assertArrayEquals(byteArrayOf(1, 2, 3), it)
                assertEquals(TerminalOutboundQueue.Admission.FULL, queue.offer(byteArrayOf(4, 5)))
                assertEquals(3, queue.retainedBytes)
                queue.close()
            }
        }
        writer.join()
        assertEquals(0, queue.retainedBytes)
        assertEquals(TerminalOutboundQueue.Admission.CLOSED, queue.offer(source))
    }

    @Test fun capacityAndCloseNeverLeaveQueuedBytes() = runTest {
        val queue = TerminalOutboundQueue(maxBytes = 100, maxPending = 2)
        repeat(2) { assertEquals(TerminalOutboundQueue.Admission.ACCEPTED, queue.offer(byteArrayOf(1))) }
        assertEquals(TerminalOutboundQueue.Admission.FULL, queue.offer(byteArrayOf(2)))
        assertEquals(2, queue.retainedBytes)
        queue.close()
        queue.close()
        assertEquals(0, queue.retainedBytes)
        val writer = launch { queue.consume { fail("Closed queue must not deliver a payload") } }
        writer.join()
    }

    @Test fun writeFailureReleasesInFlightPayloadAndCloseWakesIdleWriter() = runTest {
        val queue = TerminalOutboundQueue()
        queue.offer(byteArrayOf(1, 2))
        try {
            queue.consume { throw java.io.IOException("disconnected") }
            fail()
        } catch (_: java.io.IOException) { }
        assertEquals(0, queue.retainedBytes)
        val writer = launch(start = CoroutineStart.UNDISPATCHED) { queue.consume { fail() } }
        queue.close()
        writer.join()
        assertTrue(writer.isCompleted)
    }
}
