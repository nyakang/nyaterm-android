package com.nyakang.nyaterm.core.terminal

import com.nyakang.nyaterm.core.diagnostics.*

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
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
    private val onStatus:
        (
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
    private val outbound = TerminalOutboundQueue()
    private val transportLock = Any()
    private var ended = false
    private var startupJob: Job? = null
    private var writerJob: Job? = null
    private val inbound = Channel<ByteArray>(8)
    private val agentCommandMutex = Mutex()
    private var terminalView = WeakReference<View>(null)
    @Volatile private var currentRemoteDirectory: String? = snapshot.currentRemoteDirectory
    private val currentDirectoryParser = Osc7CurrentDirectoryParser { directory ->
        currentRemoteDirectory = directory
        onCurrentRemoteDirectory(directory)
    }

    @Volatile private var sshSession: Session? = null

    @Volatile private var shellChannel: ChannelShell? = null

    private var columns = DEFAULT_COLUMNS
    private var rows = DEFAULT_ROWS
    private var cellWidthPixels = DEFAULT_CELL_WIDTH
    private var cellHeightPixels = DEFAULT_CELL_HEIGHT

    val emulator =
        TerminalEmulator(
            this,
            columns,
            rows,
            TRANSCRIPT_ROWS,
            this,
        )

    fun write(bytes: ByteArray) {
        write(bytes, 0, bytes.size)
    }

    override fun write(data: ByteArray, offset: Int, count: Int) {
        if (count <= 0 || offset < 0 || offset > data.size - count) return
        enqueue(data, offset, count)
    }

    /** The caller captures this controller, never resolves the currently visible session at send time. */
    fun sendQuickCommand(sessionId: String, payload: ByteArray): Boolean {
        if (sessionId != snapshot.id || closed.get() || shellChannel?.isConnected != true || payload.isEmpty()) return false
        return enqueue(payload, 0, payload.size)
    }

    private fun enqueue(data: ByteArray, offset: Int, count: Int): Boolean {
        return when (outbound.offer(data, offset, count)) {
            TerminalOutboundQueue.Admission.ACCEPTED -> true
            TerminalOutboundQueue.Admission.CLOSED -> false
            TerminalOutboundQueue.Admission.FULL -> {
                Diagnostics.record(DiagnosticEvent.OUTPUT_QUEUE_FULL, snapshot.id)
                finishTransport(TerminalSessionStatus.FAILED, errorMessage =
                    appContext.getString(com.nyakang.nyaterm.R.string.terminal_input_overflow))
                false
            }
        }
    }

    private fun reportRunning(): Boolean = synchronized(transportLock) {
        if (ended) false else {
            onStatus(TerminalSessionStatus.RUNNING, null, null)
            true
        }
    }

    private fun reportStartup(phase: TerminalStartupPhase) = synchronized(transportLock) {
        if (!ended) onStartupPhase(phase)
    }

    private fun transportEnded(): Boolean = synchronized(transportLock) { ended }

    private fun finishTransport(
        status: TerminalSessionStatus,
        exitCode: Int? = null,
        errorMessage: String? = null,
    ) {
        synchronized(transportLock) {
            if (ended) return
            ended = true
            Diagnostics.record(DiagnosticEvent.SESSION_ENDED, snapshot.id, fields = buildMap {
                put(DiagnosticField.STATUS, status.ordinal.toLong())
                exitCode?.let { put(DiagnosticField.EXIT_CODE, it.toLong()) }
            })
            outbound.close()
            writerJob?.cancel()
            onStatus(status, exitCode, errorMessage)
        }
        cancelPaste()
        // Disconnect may wait on JSch locks; never block the main thread here.
        scope.launch(NonCancellable + Dispatchers.IO) {
            runCatching { shellChannel?.disconnect() }
            runCatching { sshSession?.disconnect() }
        }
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

    internal fun fileContext(): TerminalFileContext =
        TerminalFileContext(
            sessionId = snapshot.id,
            sourceHostId = snapshot.sourceHostId,
            launchSpec = snapshot.launchSpec,
            identity = identity.copySensitive(),
            currentRemoteDirectory = currentRemoteDirectory,
        )

    internal suspend fun agentContext(
        maxTranscriptChars: Int = AGENT_TRANSCRIPT_CHARS
    ): AgentTerminalContext =
        AgentTerminalContext(
            sessionId = snapshot.id,
            title = snapshot.title,
            destination = snapshot.launchSpec.destination,
            currentDirectory = currentRemoteDirectory,
            transcript = recentTranscript(maxTranscriptChars),
        )

    internal suspend fun executeAgentCommand(
        command: String,
        timeoutMs: Long = AGENT_COMMAND_TIMEOUT_MS,
    ): String =
        withContext(Dispatchers.IO) {
            agentCommandMutex.withLock {
                val normalized = command.trim()
                require(normalized.isNotBlank()) { "Command must not be blank" }
                require(normalized.length <= AGENT_MAX_COMMAND_CHARS) { "Command is too long" }
                require(
                    normalized.none { it == '\r' || it == '\n' || (it.code < 0x20 && it != '\t') }
                ) {
                    "Command contains unsupported control characters"
                }
                check(!closed.get()) { "Terminal session is closed" }
                val session =
                    sshSession?.takeIf { it.isConnected }
                        ?: throw IllegalStateException("SSH connection is unavailable")
                val directory = currentRemoteDirectory
                if (directory != null) {
                    val system =
                        probeRemoteSystem()
                            ?: throw IllegalStateException(
                                "Cannot verify remote shell for working-directory execution"
                            )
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
                    awaitAgentCommand(
                        object : AgentCommandProcess {
                            override val stdout = stdout
                            override val stderr = stderr
                            override val isClosed
                                get() = channel.isClosed || !session.isConnected

                            override val exitStatus
                                get() = channel.exitStatus
                        },
                        timeoutMs,
                    )
                } finally {
                    channel.disconnect()
                }
            }
        }

    private val forwardingMutex = Mutex()
    private val _portForwards =
        kotlinx.coroutines.flow.MutableStateFlow<List<PortForward>>(emptyList())
    internal val portForwards: kotlinx.coroutines.flow.StateFlow<List<PortForward>> = _portForwards

    internal suspend fun addPortForward(rule: PortForward) =
        withContext(Dispatchers.IO) {
            forwardingMutex.withLock {
                val session =
                    checkNotNull(sshSession?.takeIf { it.isConnected }) { "Session disconnected" }
                require(
                    _portForwards.value.none {
                        rule.conflicts(it)
                    }
                ) {
                    "Port already forwarded"
                }
                rule.bind(session)
                check(session.isConnected && sshSession === session) { "Session disconnected" }
                _portForwards.value = _portForwards.value + rule
            }
        }

    internal suspend fun removePortForward(rule: PortForward) =
        withContext(Dispatchers.IO) {
            forwardingMutex.withLock {
                val session = sshSession ?: return@withLock
                rule.addresses.forEach { rule.remove(session, it) }
                _portForwards.value = _portForwards.value - rule
            }
        }

    private val _pendingPaste = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val pendingPaste: kotlinx.coroutines.flow.StateFlow<String?> = _pendingPaste

    fun requestPaste(text: String) {
        _pendingPaste.value = text
    }

    fun cancelPaste() {
        _pendingPaste.value = null
    }

    internal suspend fun transcriptSnapshot(): String = recentTranscript(1_000_000)

    private suspend fun recentTranscript(maxChars: Int = AGENT_TRANSCRIPT_CHARS): String =
        withContext(Dispatchers.Main.immediate) {
            val limit = maxChars.coerceAtLeast(1)
            val screen = emulator.screen
            val rowCount = (limit / columns.coerceAtLeast(1) + 2).coerceAtMost(screen.activeRows)
            screen
                .getSelectedText(0, rows - rowCount, columns - 1, rows - 1)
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
        )
            return

        columns = normalizedColumns
        rows = normalizedRows
        cellWidthPixels = normalizedCellWidth
        cellHeightPixels = normalizedCellHeight
        emulator.resize(columns, rows)

        scope.launch {
            runCatching {
                shellChannel?.setPtySize(columns, rows, cellWidthPixels, cellHeightPixels)
            }
                .onFailure { error ->
                    Diagnostics.record(DiagnosticEvent.PTY_RESIZE_FAILED, snapshot.id, error)
                }
        }
        refreshView()
    }

    private val systemProbe = RemoteSystemProbe { sshSession }

    init {
        scope.launch(Dispatchers.Main.immediate) {
            try {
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
            } finally { scope.cancel() }
        }
        connect()
    }

    suspend fun probeRemoteSystem(): RemoteSystemInfo? = systemProbe.probe()

    fun close() {
        cancelPaste()
        if (!closed.compareAndSet(false, true)) return
        finishTransport(TerminalSessionStatus.CLOSED)
        inbound.cancel()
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
        clip
            .getItemAt(0)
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
        Diagnostics.record(DiagnosticEvent.EMULATOR_ERROR, snapshot.id)
    }

    override fun logWarn(tag: String, message: String) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_WARN, snapshot.id)
    }

    override fun logInfo(tag: String, message: String) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_INFO, snapshot.id)
    }

    override fun logDebug(tag: String, message: String) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_DEBUG, snapshot.id)
    }

    override fun logVerbose(tag: String, message: String) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_DEBUG, snapshot.id)
    }

    override fun logStackTraceWithMessage(tag: String, message: String, error: Exception) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_ERROR, snapshot.id, error)
    }

    override fun logStackTrace(tag: String, error: Exception) {
        Diagnostics.record(DiagnosticEvent.EMULATOR_ERROR, snapshot.id, error)
    }

    private fun connect() {
        scope.launch {
            try {
                val session =
                    SshConnectionFactory(appContext)
                        .connect(
                            host = snapshot.launchSpec.host,
                            port = snapshot.launchSpec.port,
                            identity = identity,
                            connectionId = snapshot.id,
                            jumpHostId = snapshot.launchSpec.jumpHostId,
                            onHostKeyVerification = { record ->
                                if (transportEnded()) false else {
                                    reportStartup(TerminalStartupPhase.VERIFYING_HOST_KEY)
                                    val accepted = onHostKeyVerification(record) && !transportEnded()
                                    if (accepted) reportStartup(TerminalStartupPhase.CONNECTING)
                                    accepted
                                }
                            },
                        )
                sshSession = session
                if (transportEnded()) return@launch

                reportStartup(TerminalStartupPhase.STARTING_TERMINAL)
                val channel = session.openChannel("shell") as ChannelShell
                channel.setPty(true)
                channel.setPtyType(PTY_TYPE)
                channel.setPtySize(columns, rows, cellWidthPixels, cellHeightPixels)
                val input = channel.inputStream
                val output = channel.outputStream
                shellChannel = channel
                channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                if (transportEnded()) return@launch

                restoreConfiguredPortForwards()

                if (!reportRunning()) return@launch
                Diagnostics.record(DiagnosticEvent.SHELL_STARTED, snapshot.id)
                launchWriter(output)
                snapshot.launchSpec.tmuxSession?.let { name ->
                    require(name.matches(Regex("[A-Za-z0-9_-]{1,64}")))
                    write("exec tmux new-session -A -s '$name'\n")
                }
                scheduleStartup(session)
                readRemote(channel, input)
            } catch (error: Throwable) {
                finishTransport(TerminalSessionStatus.FAILED,
                    errorMessage = error.message ?: error.javaClass.simpleName)
                if (error !is CancellationException && sshSession != null)
                    Diagnostics.record(DiagnosticEvent.SHELL_FAILED, snapshot.id, error)
            } finally {
                startupJob?.cancel()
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

    private fun launchWriter(output: OutputStream): Unit = synchronized(transportLock) {
        if (ended) return
        writerJob = scope.launch {
            try {
                outbound.consume { payload ->
                    output.write(payload)
                    output.flush()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Diagnostics.record(DiagnosticEvent.WRITE_FAILED, snapshot.id, error)
                finishTransport(TerminalSessionStatus.FAILED,
                    errorMessage = error.message ?: error.javaClass.simpleName)
            }
        }
    }

    private suspend fun restoreConfiguredPortForwards() {
        snapshot.launchSpec.portForwards.filter { it.enabled }.forEach { profile ->
            if (transportEnded()) return
            try {
                addPortForward(profile.runtime())
            } catch (error: Exception) {
                Diagnostics.record(DiagnosticEvent.PORT_FORWARD_FAILED, snapshot.id, error,
                    fields = mapOf(DiagnosticField.PORT to profile.listenPort.toLong()))
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        appContext,
                        appContext.getString(
                            com.nyakang.nyaterm.R.string.forward_restore_failed,
                            profile.listenPort,
                            error.message.orEmpty(),
                        ),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun scheduleStartup(session: Session) {
        val config = snapshot.launchSpec.startup
        if (!config.enabled) return
        startupJob = scope.launch {
            kotlinx.coroutines.delay(config.delaySeconds * 1000L)
            if (transportEnded() || sshSession !== session) return@launch
            val result = try {
                if (config.separate) {
                    val exec = session.openChannel("exec") as ChannelExec
                    try {
                        exec.setCommand(config.text.replace("\r\n", "\n"))
                        exec.setInputStream(null)
                        exec.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                        while (!exec.isClosed) kotlinx.coroutines.delay(100)
                        appContext.getString(com.nyakang.nyaterm.R.string.startup_result, exec.exitStatus)
                    } finally {
                        exec.disconnect()
                    }
                } else {
                    check(sendQuickCommand(snapshot.id, config.terminalBytes()))
                    return@launch
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                appContext.getString(com.nyakang.nyaterm.R.string.startup_failed)
            }
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(appContext, result, android.widget.Toast.LENGTH_LONG).show()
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
            finishTransport(TerminalSessionStatus.EXITED, exitCode)
        }
    }

    private companion object {
        const val TRANSCRIPT_ROWS = 5_000
        const val DEFAULT_COLUMNS = 80
        const val DEFAULT_ROWS = 24
        const val DEFAULT_CELL_WIDTH = 8
        const val DEFAULT_CELL_HEIGHT = 16
        const val MIN_TERMINAL_DIMENSION = 4
        const val REMOTE_READ_BUFFER_BYTES = 16 * 1024
        const val AGENT_TRANSCRIPT_CHARS = 16 * 1024
        const val AGENT_MAX_COMMAND_CHARS = 8 * 1024
        const val AGENT_COMMAND_TIMEOUT_MS = 60_000L
        const val PTY_TYPE = "xterm-256color"
        const val DEFAULT_SSH_USER = "root"
    }
}
