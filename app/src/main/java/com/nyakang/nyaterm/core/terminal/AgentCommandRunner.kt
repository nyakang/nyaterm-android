package com.nyakang.nyaterm.core.terminal

import java.io.InputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

internal interface AgentCommandProcess {
    val stdout: InputStream
    val stderr: InputStream
    val isClosed: Boolean
    val exitStatus: Int
}

internal class AgentCommandTimeoutException : Exception(
    "Command timed out. Its remote process may still be running; check before retrying.",
)

internal class AgentCommandFailedException(val status: Int, val output: String) : Exception(
    "Command exited with status $status\n$output".trim(),
)

/** Drains both streams without retaining unbounded output. Silence is not completion. */
internal suspend fun awaitAgentCommand(process: AgentCommandProcess, timeoutMs: Long): String {
    val output = BoundedCommandOutput(16 * 1024)
    val buffer = ByteArray(8192)
    return withTimeoutOrNull(timeoutMs) {
        while (true) {
            currentCoroutineContext().ensureActive()
            var readAny = false
            for (stream in listOf(process.stdout, process.stderr)) {
                // One chunk per stream per iteration keeps stderr and cancellation responsive.
                val available = stream.available()
                if (available > 0) {
                    val count = stream.read(buffer, 0, minOf(available, buffer.size))
                    if (count > 0) {
                        output.append(buffer, count)
                        readAny = true
                    }
                }
            }
            if (readAny) {
                yield()
                continue
            }
            if (process.isClosed) break
            delay(25)
        }
        val text = output.text()
        if (process.exitStatus != 0) throw AgentCommandFailedException(process.exitStatus, text)
        text
    } ?: throw AgentCommandTimeoutException()
}

/** A byte ring preserves the end of long command output with constant memory. */
internal class BoundedCommandOutput(private val capacity: Int) {
    private val bytes = ByteArray(capacity)
    private var start = 0
    private var size = 0
    private var truncated = false

    fun append(source: ByteArray, count: Int) {
        for (index in 0 until count) {
            if (size == capacity) {
                bytes[start] = source[index]
                start = (start + 1) % capacity
                truncated = true
            } else {
                bytes[(start + size) % capacity] = source[index]
                size++
            }
        }
    }

    fun text(): String {
        val ordered = ByteArray(size) { bytes[(start + it) % capacity] }
        // A truncated UTF-8 codepoint at the beginning must not produce replacement glyphs.
        var offset = 0
        while (offset < ordered.size && (ordered[offset].toInt() and 0xc0) == 0x80) offset++
        val text = String(ordered, offset, ordered.size - offset, Charsets.UTF_8).trimEnd()
        return if (truncated) "[Earlier output truncated]\n$text" else text
    }
}

internal fun agentExecCommand(command: String, directory: String?): String {
    if (directory == null) return command
    require(directory.startsWith('/') && directory.none { it.code < 0x20 }) {
        "Unsupported remote working directory"
    }
    val quotedDirectory = "'" + directory.replace("'", "'\\''") + "'"
    // cd failure must prevent execution in an unintended directory.
    // eval keeps compound commands behind the successful cd and preserves their exit status.
    val quotedCommand = "'" + command.replace("'", "'\\''") + "'"
    return "cd -- $quotedDirectory && eval $quotedCommand"
}
