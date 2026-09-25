package com.nyakang.nyaterm.core.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession as TermuxTerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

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
    val status: TerminalSessionStatus = TerminalSessionStatus.STARTING,
    val startupPhase: TerminalStartupPhase = TerminalStartupPhase.CONNECTING,
    val exitCode: Int? = null,
    val errorMessage: String? = null,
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
) : TerminalOutput(), TerminalSessionClient {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val outbound = Channel<ByteArray>(Channel.UNLIMITED)
    private var terminalView = WeakReference<View>(null)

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

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        onStatus(TerminalSessionStatus.CLOSED, null, null)
        outbound.close()
        runCatching { shellChannel?.disconnect() }
        runCatching { sshSession?.disconnect() }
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
            ?.let(emulator::paste)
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
                val hostKeyRepository = TofuHostKeyRepository(appContext)
                val jsch = JSch().apply {
                    setHostKeyRepository(hostKeyRepository)
                }
                val passwordSecret = (identity.auth as? ResolvedSshAuth.Password)?.secret
                val interactiveAuth = SshInteractiveAuth(
                    username = identity.username,
                    password = passwordSecret,
                    otp = identity.otp,
                    hostKeyRepository = hostKeyRepository,
                    onHostKeyVerification = { record ->
                        onStartupPhase(TerminalStartupPhase.VERIFYING_HOST_KEY)
                        val accepted = onHostKeyVerification(record)
                        if (accepted) {
                            onStartupPhase(TerminalStartupPhase.CONNECTING)
                        }
                        accepted
                    },
                )
                val preferredAuthentications = when (val auth = identity.auth) {
                    ResolvedSshAuth.None -> "none"
                    ResolvedSshAuth.Agent -> {
                        throw IllegalStateException("SSH Agent authentication is not available yet")
                    }
                    is ResolvedSshAuth.Password -> {
                        val secret = auth.secret
                        if (secret == null) {
                            if (auth.allowRuntimePrompt) {
                                throw IllegalStateException("SSH password is required")
                            }
                            throw IllegalStateException("SSH password is unavailable")
                        }
                        "password,keyboard-interactive"
                    }
                    is ResolvedSshAuth.PublicKey -> {
                        try {
                            jsch.addIdentity(
                                "nyaterm-${snapshot.id}",
                                auth.privateKey,
                                null,
                                auth.passphrase,
                            )
                        } finally {
                            auth.privateKey.fill(0)
                            auth.passphrase?.fill(0)
                        }
                        if (identity.otp == null) {
                            "publickey"
                        } else {
                            "publickey,keyboard-interactive"
                        }
                    }
                }
                val session = jsch.getSession(
                    identity.username,
                    snapshot.launchSpec.host,
                    snapshot.launchSpec.port,
                ).apply {
                    passwordSecret?.let(::setPassword)
                    setUserInfo(interactiveAuth)
                    setConfig("StrictHostKeyChecking", "ask")
                    setConfig("kex", SAFE_KEX_ALGORITHMS)
                    setConfig("PreferredAuthentications", preferredAuthentications)
                    setConfig(
                        "enable_auth_none",
                        if (identity.auth == ResolvedSshAuth.None) "yes" else "no",
                    )
                    setServerAliveInterval(SERVER_ALIVE_INTERVAL_MS)
                    setServerAliveCountMax(SERVER_ALIVE_COUNT_MAX)
                }
                sshSession = session
                try {
                    session.connect(CONNECT_TIMEOUT_MS)
                    if (interactiveAuth.otpUsed) {
                        identity.otp?.onAccepted?.invoke()
                    }
                } finally {
                    passwordSecret?.fill(0)
                    identity.otp?.secret?.fill(0)
                }
                hostKeyRepository.commitPending()
                if (closed.get()) return@launch

                onStartupPhase(TerminalStartupPhase.STARTING_TERMINAL)
                val channel = session.openChannel("shell") as ChannelShell
                channel.setPty(true)
                channel.setPtyType(PTY_TYPE)
                channel.setPtySize(columns, rows, cellWidthPixels, cellHeightPixels)
                val input = channel.inputStream
                val output = channel.outputStream
                shellChannel = channel
                channel.connect(CONNECT_TIMEOUT_MS)
                if (closed.get()) return@launch

                onStatus(TerminalSessionStatus.RUNNING, null, null)
                launchWriter(output)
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

    private fun readRemote(channel: ChannelShell, input: InputStream) {
        val buffer = ByteArray(REMOTE_READ_BUFFER_BYTES)
        while (!closed.get()) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            val payload = buffer.copyOf(read)
            mainHandler.post {
                if (!closed.get()) {
                    emulator.append(payload, payload.size)
                    refreshView()
                }
            }
        }

        if (!closed.get()) {
            val exitCode = channel.exitStatus.takeIf { it >= 0 }
            onStatus(TerminalSessionStatus.EXITED, exitCode, null)
        }
    }

    private companion object {
        const val LOG_TAG = "NyaTermSshSession"
        const val TRANSCRIPT_ROWS = 5_000
        const val DEFAULT_COLUMNS = 80
        const val DEFAULT_ROWS = 24
        const val DEFAULT_CELL_WIDTH = 8
        const val DEFAULT_CELL_HEIGHT = 16
        const val MIN_TERMINAL_DIMENSION = 4
        const val CONNECT_TIMEOUT_MS = 15_000
        const val SERVER_ALIVE_INTERVAL_MS = 15_000
        const val SERVER_ALIVE_COUNT_MAX = 3
        const val REMOTE_READ_BUFFER_BYTES = 16 * 1024
        const val PTY_TYPE = "xterm-256color"
        const val DEFAULT_SSH_USER = "root"
        const val SAFE_KEX_ALGORITHMS =
            "curve25519-sha256," +
                "curve25519-sha256@libssh.org," +
                "ecdh-sha2-nistp256," +
                "ecdh-sha2-nistp384," +
                "ecdh-sha2-nistp521," +
                "diffie-hellman-group16-sha512," +
                "diffie-hellman-group18-sha512," +
                "diffie-hellman-group14-sha256"
    }
}
