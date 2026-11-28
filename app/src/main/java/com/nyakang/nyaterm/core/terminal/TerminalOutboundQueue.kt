package com.nyakang.nyaterm.core.terminal

import kotlinx.coroutines.channels.Channel

/** Includes the writer's current payload in the byte budget. Admission is all-or-nothing. */
internal class TerminalOutboundQueue(
    private val maxBytes: Int = 1024 * 1024,
    maxPending: Int = 256,
) {
    enum class Admission { ACCEPTED, CLOSED, FULL }

    private val lock = Any()
    private var stopped = false
    private var bytes = 0
    private val channel = Channel<ByteArray>(maxPending, onUndeliveredElement = ::release)

    fun offer(source: ByteArray, offset: Int = 0, count: Int = source.size): Admission =
        synchronized(lock) {
            if (stopped) return Admission.CLOSED
            require(offset >= 0 && count >= 0 && offset <= source.size - count)
            if (count > maxBytes - bytes) return Admission.FULL
            val copy = source.copyOfRange(offset, offset + count)
            bytes += count
            if (channel.trySend(copy).isSuccess) Admission.ACCEPTED
            else {
                bytes -= count
                Admission.FULL
            }
        }

    suspend fun consume(write: (ByteArray) -> Unit) {
        for (payload in channel) {
            try { write(payload) } finally { release(payload) }
        }
    }

    fun close() = synchronized(lock) {
        stopped = true
        channel.cancel()
    }

    internal val retainedBytes: Int get() = synchronized(lock) { bytes }

    private fun release(payload: ByteArray) = synchronized(lock) {
        bytes -= payload.size
    }
}
