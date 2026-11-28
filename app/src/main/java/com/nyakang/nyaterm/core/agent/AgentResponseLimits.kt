package com.nyakang.nyaterm.core.agent

import java.io.BufferedReader

internal class AgentResponseTooLargeException : Exception("AI response exceeded the size limit")

internal object AgentResponseLimits {
    const val BYTES = 8L * 1024 * 1024
    const val LINE_CHARS = 256 * 1024
    const val CONTENT_CHARS = 512 * 1024
    const val ARGUMENT_CHARS = 64 * 1024

    fun check(size: Int, limit: Int) {
        if (size > limit) throw AgentResponseTooLargeException()
    }

    fun append(target: StringBuilder, value: String, limit: Int) {
        if (value.length > limit - target.length) throw AgentResponseTooLargeException()
        target.append(value)
    }
}

/** BufferedReader.readLine() allocates without a bound before the caller can check. */
internal fun BufferedReader.limitedLines(): Sequence<String> = sequence {
    while (true) {
        val line = StringBuilder()
        while (true) {
            val next = read()
            if (next == -1) {
                if (line.isNotEmpty()) yield(line.toString())
                return@sequence
            }
            if (next == '\n'.code || next == '\r'.code) {
                if (next == '\r'.code) {
                    mark(1)
                    if (read() != '\n'.code) reset()
                }
                break
            }
            if (line.length == AgentResponseLimits.LINE_CHARS) throw AgentResponseTooLargeException()
            line.append(next.toChar())
        }
        yield(line.toString())
    }
}

/** A monotonic-clock gate: constructing the snapshot is itself throttled. */
internal class AgentPartialEmitter(
    private val emit: (String) -> Unit,
    private val nanoTime: () -> Long,
) {
    private var emittedAt: Long? = null
    private var last = ""

    fun update(snapshot: () -> String) {
        val now = nanoTime()
        if (emittedAt?.let { now - it < STREAM_UI_INTERVAL_NANOS } == true) return
        val text = snapshot()
        if (text == last) return
        emit(text)
        last = text
        emittedAt = now
    }

    fun finish(text: String) {
        if (text.isNotBlank() && text != last) {
            emit(text)
            last = text
        }
    }
}
