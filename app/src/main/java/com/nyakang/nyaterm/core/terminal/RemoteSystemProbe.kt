package com.nyakang.nyaterm.core.terminal

import android.os.SystemClock
import android.util.Log
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class RemoteSystemProbe(private val sessionProvider: () -> Session?) {
    private val remoteSystemProbeMutex = Mutex()
    private var remoteSystemProbeAttempted = false
    private var cachedRemoteSystemInfo: RemoteSystemInfo? = null

    suspend fun probe(): RemoteSystemInfo? =
        withContext(Dispatchers.IO) {
            remoteSystemProbeMutex.withLock {
                cachedRemoteSystemInfo?.let {
                    return@withLock it
                }
                if (remoteSystemProbeAttempted) return@withLock null

                val session = sessionProvider()?.takeIf { it.isConnected } ?: return@withLock null
                remoteSystemProbeAttempted = true

                val unixInfo = runCatching {
                    executeProbeCommand(session, UNIX_SYSTEM_PROBE_COMMAND)
                }
                    .onFailure { error ->
                        Log.d(LOG_TAG, "Unix remote-system probe failed", error)
                    }
                    .getOrNull()
                    ?.let(::parseUnixProbeOutput)

                val detected =
                    unixInfo
                        ?: runCatching {
                                executeProbeCommand(session, WINDOWS_SYSTEM_PROBE_COMMAND)
                            }
                            .onFailure { error ->
                                Log.d(LOG_TAG, "Windows remote-system probe failed", error)
                            }
                            .getOrNull()
                            ?.let(::parseWindowsProbeOutput)

                cachedRemoteSystemInfo = detected
                detected
            }
        }

    private fun executeProbeCommand(session: Session, command: String): String? {
        val channel = session.openChannel("exec") as ChannelExec
        return try {
            channel.setCommand(command)
            val input = channel.inputStream
            channel.connect(PROBE_CONNECT_TIMEOUT_MS)

            val output = ByteArrayOutputStream()
            val buffer = ByteArray(PROBE_READ_BUFFER_BYTES)
            val deadline = SystemClock.elapsedRealtime() + PROBE_READ_TIMEOUT_MS

            while (
                channel.isConnected &&
                    SystemClock.elapsedRealtime() < deadline &&
                    output.size() < MAX_PROBE_OUTPUT_BYTES
            ) {
                val available = input.available()
                if (available > 0) {
                    val remaining = MAX_PROBE_OUTPUT_BYTES - output.size()
                    val read =
                        input.read(
                            buffer,
                            0,
                            minOf(buffer.size, available, remaining),
                        )
                    if (read > 0) output.write(buffer, 0, read)
                    continue
                }
                if (channel.isClosed) break
                Thread.sleep(PROBE_POLL_INTERVAL_MS)
            }

            while (input.available() > 0 && output.size() < MAX_PROBE_OUTPUT_BYTES) {
                val remaining = MAX_PROBE_OUTPUT_BYTES - output.size()
                val read =
                    input.read(
                        buffer,
                        0,
                        minOf(buffer.size, input.available(), remaining),
                    )
                if (read <= 0) break
                output.write(buffer, 0, read)
            }

            output.toString(Charsets.UTF_8.name()).trim().takeIf(String::isNotEmpty)
        } finally {
            runCatching { channel.disconnect() }
        }
    }

    private fun parseUnixProbeOutput(output: String): RemoteSystemInfo? {
        val osMarker = output.indexOf(UNIX_OS_MARKER)
        val unameMarker = output.indexOf(UNIX_UNAME_MARKER)
        val archMarker = output.indexOf(UNIX_ARCH_MARKER)
        if (osMarker < 0 || unameMarker <= osMarker || archMarker <= unameMarker) return null

        val osRelease =
            output
                .substring(
                    osMarker + UNIX_OS_MARKER.length,
                    unameMarker,
                )
                .trim()
        val uname =
            output
                .substring(
                    unameMarker + UNIX_UNAME_MARKER.length,
                    archMarker,
                )
                .trim()
        val arch = output.substring(archMarker + UNIX_ARCH_MARKER.length).trim()
        val os = listOf(osRelease, uname).filter(String::isNotBlank).joinToString(" ")
        return if (os.isBlank() && arch.isBlank()) null else RemoteSystemInfo(os = os, arch = arch)
    }

    private fun parseWindowsProbeOutput(output: String): RemoteSystemInfo? {
        val archMarker = output.indexOf(WINDOWS_ARCH_MARKER)
        if (archMarker < 0) return null
        val os = output.substring(0, archMarker).trim()
        val arch = output.substring(archMarker + WINDOWS_ARCH_MARKER.length).trim()
        return if (os.isBlank() && arch.isBlank()) null else RemoteSystemInfo(os = os, arch = arch)
    }

    private companion object {
        const val LOG_TAG = "NyaTermSystemProbe"
        const val PROBE_CONNECT_TIMEOUT_MS = 3_000
        const val PROBE_READ_TIMEOUT_MS = 3_000L
        const val PROBE_POLL_INTERVAL_MS = 25L
        const val PROBE_READ_BUFFER_BYTES = 4 * 1024
        const val MAX_PROBE_OUTPUT_BYTES = 32 * 1024
        const val UNIX_OS_MARKER = "__NYATERM_OS_RELEASE__"
        const val UNIX_UNAME_MARKER = "__NYATERM_UNAME_S__"
        const val UNIX_ARCH_MARKER = "__NYATERM_UNAME_M__"
        const val WINDOWS_ARCH_MARKER = "__NYATERM_ARCH__"
        const val UNIX_SYSTEM_PROBE_COMMAND =
            "printf '$UNIX_OS_MARKER\\n'; cat /etc/os-release 2>/dev/null; " +
                "printf '\\n$UNIX_UNAME_MARKER\\n'; uname -s 2>/dev/null; " +
                "printf '\\n$UNIX_ARCH_MARKER\\n'; uname -m 2>/dev/null"
        const val WINDOWS_SYSTEM_PROBE_COMMAND =
            "cmd /c \"ver & echo $WINDOWS_ARCH_MARKER & echo %PROCESSOR_ARCHITECTURE%\""
    }
}
