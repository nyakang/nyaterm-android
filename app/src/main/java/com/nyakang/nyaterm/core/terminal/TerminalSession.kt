package com.nyakang.nyaterm.core.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.Session
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.auth.copySensitive
import com.nyakang.nyaterm.core.ssh.SshConnectionFactory
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession as TermuxTerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class TerminalSessionStatus {
    STARTING,
    RUNNING,
    EXITED,
    FAILED,
    CLOSED,
}

enum class TerminalStartupPhase {
    CONNECTING,
    VERIFYING_HOST_KEY,
    STARTING_TERMINAL,
}

data class TerminalSessionSnapshot(
    val id: String,
    val title: String,
    val launchSpec: TerminalLaunchSpec,
    val sourceHostId: String? = null,
    val currentRemoteDirectory: String? = null,
    val status: TerminalSessionStatus = TerminalSessionStatus.STARTING,
    val startupPhase: TerminalStartupPhase = TerminalStartupPhase.CONNECTING,
    val exitCode: Int? = null,
    val errorMessage: String? = null,
)

internal data class TerminalFileContext(
    val sessionId: String,
    val sourceHostId: String?,
    val launchSpec: TerminalLaunchSpec,
    val identity: ResolvedSshIdentity,
    val currentRemoteDirectory: String?,
)

internal class TerminalSession(
    context: Context,
    private val snapshot: TerminalSessionSnapshot,
    private val identity: ResolvedSshIdentity,
    private val onStatus: (
        status: TerminalSessionStatus,
        exitCode: Int?,
        errorMessage: String?,
    ) -> Unit,
    private val onStartupPhase: (TerminalStartupPhase) -> Unit,
    private val onHostKeyVerification: (KnownHostRecord) -> Boolean,
    private val onCurrentRemoteDirectory: (String) -> Unit,
) : TerminalOutput(), TerminalSessionClient {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val outbound = Channel<ByteArray>(Channel.UNLIMITED)
    private val inbound = Channel<ByteArray>(8)
    private val agentCommandMutex = Mutex()
    private var terminalView = WeakReference<View>(null)
    private val remoteSystemProbeMutex = Mutex()
    private var remoteSystemProbeAttempted = false
    private var cachedRemoteSystemInfo: RemoteSystemInfo? = null
    @Volatile
    private var currentRemoteDirectory: String? = snapshot.currentRemoteDirectory
    private val currentDirectoryParser = Osc7CurrentDirectoryParser { directory ->
        currentRemoteDirectory = directory
        onCurrentRemoteDirectory(directory)
    }

    @Volatile
    private var sshSession: Session? = null

    @Volatile
    private var shellChannel: ChannelShell? = null

    private var columns = DEFAULT_COLUMNS
    private var rows = DEFAULT_ROWS
    private var cellWidthPixels = DEFAULT_CELL_WIDTH
    private var cellHeightPixels = DEFAULT_CELL_HEIGHT

    val emulator = TerminalEmulator(
        this,
        columns,
        rows,
        TRANSCRIPT_ROWS,
        this,
    )

    init {
        scope.launch(Dispatchers.Main.immediate) {
            while (!closed.get()) {
                val first = inbound.receiveCatching().getOrNull() ?: break
                emulator.append(first, first.size)
                repeat(3) {
                    val next = inbound.tryReceive().getOrNull()
                    if (next != null) emulator.append(next, next.size)
                }
                refreshView()
                delay(16) // Bound parsing work per frame and let input/layout run.
            }
        }
        connect()
    }

    fun write(bytes: ByteArray) {
        write(bytes, 0, bytes.size)
    }

    override fun write(data: ByteArray, offset: Int, count: Int) {
        if (closed.get() || count <= 0 || offset < 0 || offset + count > data.size) return
        outbound.trySend(data.copyOfRange(offset, offset + count))
    }

    fun attachToView(view: View) {
        terminalView = WeakReference(view)
        refreshView()
    }

    fun detachFromView(view: View) {
        if (terminalView.get() === view) terminalView.clear()
    }

    fun refreshView() {
        terminalView.get()?.postInvalidateOnAnimation()
    }

    internal fun fileContext(): TerminalFileContext = TerminalFileContext(
        sessionId = snapshot.id,
        sourceHostId = snapshot.sourceHostId,
        launchSpec = snapshot.launchSpec,
        identity = identity.copySensitive(),
        currentRemoteDirectory = currentRemoteDirectory,
    )

    internal suspend fun agentContext(
        maxTranscriptChars: Int = AGENT_TRANSCRIPT_CHARS,
    ): AgentTerminalContext = AgentTerminalContext(
        sessionId = snapshot.id,
        title = snapshot.title,
        destination = snapshot.launchSpec.destination,
        currentDirectory = currentRemoteDirectory,
        transcript = recentTranscript(maxTranscriptChars),
    )

    internal suspend fun executeAgentCommand(
        command: String,
        timeoutMs: Long = AGENT_COMMAND_TIMEOUT_MS,
    ): String = withContext(Dispatchers.IO) {
        agentCommandMutex.withLock {
            val normalized = command.trim()
            require(normalized.isNotBlank()) { "Command must not be blank" }
            require(normalized.length <= AGENT_MAX_COMMAND_CHARS) { "Command is too long" }
            require(normalized.none { it == '\r' || it == '\n' || (it.code < 0x20 && it != '\t') }) {
                "Command contains unsupported control characters"
            }
            check(!closed.get()) { "Terminal session is closed" }
            val session = sshSession?.takeIf { it.isConnected }
                ?: throw IllegalStateException("SSH connection is unavailable")
            val directory = currentRemoteDirectory
            if (directory != null) {
                val system = probeRemoteSystem()
                    ?: throw IllegalStateException("Cannot verify remote shell for working-directory execution")
                check(!system.os.contains("Windows", ignoreCase = true)) {
                    "Working-directory execution is currently supported on Unix hosts only"
                }
            }
            val channel = session.openChannel("exec") as ChannelExec
            try {
                channel.setCommand(agentExecCommand(normalized, directory))
                channel.setInputStream(null)
                val stdout = channel.inputStream
                val stderr = channel.extInputStream
                channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                currentCoroutineContext().ensureActive()
                awaitAgentCommand(object : AgentCommandProcess {
                    override val stdout = stdout
                    override val stderr = stderr
                    override val isClosed get() = channel.isClosed || !session.isConnected
                    override val exitStatus get() = channel.exitStatus
                }, timeoutMs)
            } finally {
                channel.disconnect()
            }
        }
    }

    private val forwardingMutex = Mutex()
    private val _portForwards = kotlinx.coroutines.flow.MutableStateFlow<List<PortForward>>(emptyList())
    internal val portForwards: kotlinx.coroutines.flow.StateFlow<List<PortForward>> = _portForwards
    internal suspend fun addPortForward(rule: PortForward) = withContext(Dispatchers.IO) {
        forwardingMutex.withLock {
            val session = checkNotNull(sshSession?.takeIf { it.isConnected }) { "Session disconnected" }
            require(_portForwards.value.none { it.remote == rule.remote && it.listenPort == rule.listenPort }) { "Port already forwarded" }
            if (rule.remote) session.setPortForwardingR("127.0.0.1", rule.listenPort, rule.targetHost, rule.targetPort)
            else session.setPortForwardingL("127.0.0.1", rule.listenPort, rule.targetHost, rule.targetPort)
            check(session.isConnected && sshSession === session) { "Session disconnected" }
            _portForwards.value = _portForwards.value + rule
        }
    }
    internal suspend fun removePortForward(rule: PortForward) = withContext(Dispatchers.IO) {
        forwardingMutex.withLock {
            val session = sshSession ?: return@withLock
            if (rule.remote) session.delPortForwardingR("127.0.0.1", rule.listenPort)
            else session.delPortForwardingL("127.0.0.1", rule.listenPort)
            _portForwards.value = _portForwards.value - rule
        }
    }

    private val _pendingPaste = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val pendingPaste: kotlinx.coroutines.flow.StateFlow<String?> = _pendingPaste
    fun requestPaste(text: String) { _pendingPaste.value = text }
    fun cancelPaste() { _pendingPaste.value = null }
    internal suspend fun transcriptSnapshot(): String = recentTranscript(1_000_000)

    private suspend fun recentTranscript(maxChars: Int = AGENT_TRANSCRIPT_CHARS): String =
        withContext(Dispatchers.Main.immediate) {
            val limit = maxChars.coerceAtLeast(1)
            val screen = emulator.screen
            val rowCount = (limit / columns.coerceAtLeast(1) + 2).coerceAtMost(screen.activeRows)
            screen.getSelectedText(0, rows - rowCount, columns - 1, rows - 1)
                .trimEnd()
                .takeLast(limit)
        }

    fun resize(
        newColumns: Int,
        newRows: Int,
        newCellWidthPixels: Int,
        newCellHeightPixels: Int,
    ) {
        val normalizedColumns = newColumns.coerceAtLeast(MIN_TERMINAL_DIMENSION)
        val normalizedRows = newRows.coerceAtLeast(MIN_TERMINAL_DIMENSION)
        val normalizedCellWidth = newCellWidthPixels.coerceAtLeast(1)
        val normalizedCellHeight = newCellHeightPixels.coerceAtLeast(1)
        if (
            normalizedColumns == columns &&
            normalizedRows == rows &&
            normalizedCellWidth == cellWidthPixels &&
            normalizedCellHeight == cellHeightPixels
        ) return

        columns = normalizedColumns
        rows = normalizedRows
        cellWidthPixels = normalizedCellWidth
        cellHeightPixels = normalizedCellHeight
        emulator.resize(columns, rows)

        scope.launch {
            runCatching {
                shellChannel?.setPtySize(columns, rows, cellWidthPixels, cellHeightPixels)
            }.onFailure { error ->
                Log.w(LOG_TAG, "Failed to resize SSH PTY", error)
            }
        }
        refreshView()
    }

    suspend fun probeRemoteSystem(): RemoteSystemInfo? = withContext(Dispatchers.IO) {
        remoteSystemProbeMutex.withLock {
            cachedRemoteSystemInfo?.let { return@withLock it }
            if (remoteSystemProbeAttempted) return@withLock null

            val session = sshSession?.takeIf { it.isConnected } ?: return@withLock null
            remoteSystemProbeAttempted = true

            val unixInfo = runCatching {
                executeProbeCommand(session, UNIX_SYSTEM_PROBE_COMMAND)
            }.onFailure { error ->
                Log.d(LOG_TAG, "Unix remote-system probe failed", error)
            }.getOrNull()
                ?.let(::parseUnixProbeOutput)

            val detected = unixInfo ?: runCatching {
                executeProbeCommand(session, WINDOWS_SYSTEM_PROBE_COMMAND)
            }.onFailure { error ->
                Log.d(LOG_TAG, "Windows remote-system probe failed", error)
            }.getOrNull()
                ?.let(::parseWindowsProbeOutput)

            cachedRemoteSystemInfo = detected
            detected
        }
    }

    fun close() {
        cancelPaste()
        if (!closed.compareAndSet(false, true)) return
        onStatus(TerminalSessionStatus.CLOSED, null, null)
        outbound.close()
        inbound.cancel()
        runCatching { shellChannel?.disconnect() }
        runCatching { sshSession?.disconnect() }
        identity.clearSensitiveData()
        scope.cancel()
        terminalView.clear()
    }

    override fun titleChanged(oldTitle: String?, newTitle: String?) {
        refreshView()
    }

    override fun onCopyTextToClipboard(text: String) {
        val view = terminalView.get() ?: return
        val clipboard = view.context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("terminal", text))
    }

    override fun onPasteTextFromClipboard() {
        val view = terminalView.get() ?: return
        val clipboard = view.context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        clip.getItemAt(0)
            .coerceToText(view.context)
            ?.toString()
            ?.takeIf(String::isNotEmpty)
            ?.let(::requestPaste)
    }

    override fun onBell() {
        terminalView.get()?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    override fun onColorsChanged() {
        refreshView()
    }


    override fun onTextChanged(changedSession: TermuxTerminalSession) {
        refreshView()
    }

    override fun onTitleChanged(changedSession: TermuxTerminalSession) {
        refreshView()
    }

    override fun onSessionFinished(finishedSession: TermuxTerminalSession) = Unit

    override fun onCopyTextToClipboard(session: TermuxTerminalSession, text: String) {
        onCopyTextToClipboard(text)
    }

    override fun onPasteTextFromClipboard(session: TermuxTerminalSession?) {
        onPasteTextFromClipboard()
    }

    override fun onBell(session: TermuxTerminalSession) {
        onBell()
    }

    override fun onColorsChanged(session: TermuxTerminalSession) {
        onColorsChanged()
    }

    override fun onTerminalCursorStateChange(state: Boolean) {
        refreshView()
    }

    override fun getTerminalCursorStyle(): Int? = null

    override fun logError(tag: String, message: String) {
        Log.e(tag, message)
    }

    override fun logWarn(tag: String, message: String) {
        Log.w(tag, message)
    }

    override fun logInfo(tag: String, message: String) {
        Log.i(tag, message)
    }

    override fun logDebug(tag: String, message: String) {
        Log.d(tag, message)
    }

    override fun logVerbose(tag: String, message: String) {
        Log.v(tag, message)
    }

    override fun logStackTraceWithMessage(tag: String, message: String, error: Exception) {
        Log.e(tag, message, error)
    }

    override fun logStackTrace(tag: String, error: Exception) {
        Log.e(tag, error.message ?: error.javaClass.simpleName, error)
    }

    private fun connect() {
        scope.launch {
            try {
                val session = SshConnectionFactory(appContext).connect(
                    host = snapshot.launchSpec.host,
                    port = snapshot.launchSpec.port,
                    identity = identity,
                    connectionId = snapshot.id,
                    jumpHostId = snapshot.launchSpec.jumpHostId,
                    onHostKeyVerification = { record ->
                        onStartupPhase(TerminalStartupPhase.VERIFYING_HOST_KEY)
                        val accepted = onHostKeyVerification(record)
                        if (accepted) {
                            onStartupPhase(TerminalStartupPhase.CONNECTING)
                        }
                        accepted
                    },
                )
                sshSession = session
                if (closed.get()) return@launch

                onStartupPhase(TerminalStartupPhase.STARTING_TERMINAL)
                val channel = session.openChannel("shell") as ChannelShell
                channel.setPty(true)
                channel.setPtyType(PTY_TYPE)
                channel.setPtySize(columns, rows, cellWidthPixels, cellHeightPixels)
                val input = channel.inputStream
                val output = channel.outputStream
                shellChannel = channel
                channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                if (closed.get()) return@launch

                onStatus(TerminalSessionStatus.RUNNING, null, null)
                launchWriter(output)
                snapshot.launchSpec.tmuxSession?.let { name ->
                    require(name.matches(Regex("[A-Za-z0-9_-]{1,64}")))
                    write("exec tmux new-session -A -s '$name'\n")
                }
                readRemote(channel, input)
            } catch (error: Throwable) {
                if (!closed.get()) {
                    onStatus(
                        TerminalSessionStatus.FAILED,
                        null,
                        error.message ?: error.javaClass.simpleName,
                    )
                }
                Log.e(LOG_TAG, "SSH session failed for ${snapshot.launchSpec.destination}", error)
            } finally {
                runCatching { shellChannel?.disconnect() }
                runCatching { sshSession?.disconnect() }
                shellChannel = null
                sshSession = null
                _portForwards.value = emptyList()
                inbound.close()
                identity.clearSensitiveData()
            }
        }
    }

    private fun launchWriter(output: OutputStream) {
        scope.launch {
            try {
                for (payload in outbound) {
                    output.write(payload)
                    output.flush()
                }
            } catch (error: Throwable) {
                if (!closed.get()) Log.w(LOG_TAG, "SSH writer stopped", error)
            }
        }
    }

    private suspend fun readRemote(channel: ChannelShell, input: InputStream) {
        val buffer = ByteArray(REMOTE_READ_BUFFER_BYTES)
        while (!closed.get()) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            val payload = buffer.copyOf(read)
            currentDirectoryParser.consume(payload)
            // A bounded channel applies backpressure instead of filling the main looper.
            inbound.send(payload)
        }

        if (!closed.get()) {
            val exitCode = channel.exitStatus.takeIf { it >= 0 }
            onStatus(TerminalSessionStatus.EXITED, exitCode, null)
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
                    val read = input.read(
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
                val read = input.read(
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

        val osRelease = output.substring(
            osMarker + UNIX_OS_MARKER.length,
            unameMarker,
        ).trim()
        val uname = output.substring(
            unameMarker + UNIX_UNAME_MARKER.length,
            archMarker,
        ).trim()
        val arch = output.substring(archMarker + UNIX_ARCH_MARKER.length).trim()
        val os = listOf(osRelease, uname)
            .filter(String::isNotBlank)
            .joinToString(" ")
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
        const val LOG_TAG = "NyaTermSshSession"
        const val TRANSCRIPT_ROWS = 5_000
        const val DEFAULT_COLUMNS = 80
        const val DEFAULT_ROWS = 24
        const val DEFAULT_CELL_WIDTH = 8
        const val DEFAULT_CELL_HEIGHT = 16
        const val MIN_TERMINAL_DIMENSION = 4
        const val REMOTE_READ_BUFFER_BYTES = 16 * 1024
        const val PROBE_CONNECT_TIMEOUT_MS = 3_000
        const val PROBE_READ_TIMEOUT_MS = 3_000L
        const val PROBE_POLL_INTERVAL_MS = 25L
        const val PROBE_READ_BUFFER_BYTES = 4 * 1024
        const val MAX_PROBE_OUTPUT_BYTES = 32 * 1024
        const val AGENT_TRANSCRIPT_CHARS = 16 * 1024
        const val AGENT_MAX_COMMAND_CHARS = 8 * 1024
        const val AGENT_COMMAND_TIMEOUT_MS = 60_000L
        const val PTY_TYPE = "xterm-256color"
        const val DEFAULT_SSH_USER = "root"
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
