package com.nyakang.nyaterm.core.terminal

import android.content.Context
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

internal class TerminalSessionManager(
    context: Context,
    private val onStateChanged: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val controllers = ConcurrentHashMap<String, TerminalSession>()
    private val hostKeyResponses = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val _sessions = MutableStateFlow<List<TerminalSessionSnapshot>>(emptyList())
    private val _hostKeyVerificationRequests =
        MutableStateFlow<List<HostKeyVerificationRequest>>(emptyList())

    val sessions: StateFlow<List<TerminalSessionSnapshot>> = _sessions.asStateFlow()
    val hostKeyVerificationRequests: StateFlow<List<HostKeyVerificationRequest>> =
        _hostKeyVerificationRequests.asStateFlow()

    fun createSession(
        spec: TerminalLaunchSpec,
        identity: ResolvedSshIdentity,
        sourceHostId: String?,
    ): String {
        val id = UUID.randomUUID().toString()
        val snapshot = TerminalSessionSnapshot(
            id = id,
            title = when (spec.kind) {
                ShellKind.SSH -> "SSH ${spec.destination}"
            },
            launchSpec = spec,
            sourceHostId = sourceHostId,
        )
        _sessions.update { current -> current + snapshot }
        onStateChanged()

        val controller = TerminalSession(
            context = appContext,
            snapshot = snapshot,
            identity = identity,
            onStatus = { status, exitCode, errorMessage ->
                updateSession(id) {
                    it.copy(
                        status = status,
                        exitCode = exitCode,
                        errorMessage = errorMessage,
                    )
                }
                if (status != TerminalSessionStatus.STARTING && status != TerminalSessionStatus.RUNNING)
                    rejectHostKeyRequestsForSession(id)
            },
            onStartupPhase = { startupPhase ->
                updateSession(id) {
                    if (it.status == TerminalSessionStatus.STARTING) {
                        it.copy(startupPhase = startupPhase)
                    } else {
                        it
                    }
                }
            },
            onHostKeyVerification = { record ->
                requestHostKeyVerification(id, record)
            },
            onCurrentRemoteDirectory = { directory ->
                updateSession(id) {
                    if (it.currentRemoteDirectory == directory) it
                    else it.copy(currentRemoteDirectory = directory)
                }
            },
        )
        controllers[id] = controller
        return id
    }

    fun closeSession(id: String) {
        rejectHostKeyRequestsForSession(id)
        controllers[id]?.close()
    }

    fun removeSession(id: String) {
        rejectHostKeyRequestsForSession(id)
        controllers.remove(id)?.close()
        _sessions.update { sessions -> sessions.filterNot { it.id == id } }
        onStateChanged()
    }

    fun respondHostKeyVerification(requestId: String, accepted: Boolean) {
        hostKeyResponses.remove(requestId)?.complete(accepted)
        _hostKeyVerificationRequests.update { requests ->
            requests.filterNot { it.requestId == requestId }
        }
        onStateChanged()
    }

    fun controller(id: String): TerminalSession? = controllers[id]

    fun fileContext(id: String): TerminalFileContext? = controllers[id]?.fileContext()

    suspend fun probeRemoteSystem(id: String): RemoteSystemInfo? =
        controllers[id]?.probeRemoteSystem()

    fun activeSessions(): List<TerminalSessionSnapshot> =
        _sessions.value.filter {
            it.status == TerminalSessionStatus.STARTING ||
                it.status == TerminalSessionStatus.RUNNING
        }

    fun closeAll() {
        hostKeyResponses.forEach { (_, response) -> response.complete(false) }
        hostKeyResponses.clear()
        _hostKeyVerificationRequests.value = emptyList()
        controllers.values.forEach(TerminalSession::close)
        controllers.clear()
        _sessions.value = emptyList()
        onStateChanged()
    }

    private fun requestHostKeyVerification(
        sessionId: String,
        record: KnownHostRecord,
    ): Boolean {
        val requestId = UUID.randomUUID().toString()
        val response = CompletableDeferred<Boolean>()
        hostKeyResponses[requestId] = response
        _hostKeyVerificationRequests.update { current ->
            current + HostKeyVerificationRequest(
                requestId = requestId,
                sessionId = sessionId,
                hostIdentifier = record.hostIdentifier,
                keyType = record.keyType,
                fingerprintSha256 = record.fingerprintSha256,
            )
        }
        // The transport can terminate between entering the callback and publishing the prompt.
        if (_sessions.value.none { it.id == sessionId && it.status == TerminalSessionStatus.STARTING })
            respondHostKeyVerification(requestId, false)
        onStateChanged()
        return try {
            runBlocking {
                withTimeoutOrNull(HOST_KEY_PROMPT_TIMEOUT_MS) {
                    response.await()
                } ?: false
            }
        } finally {
            hostKeyResponses.remove(requestId)
            _hostKeyVerificationRequests.update { requests ->
                requests.filterNot { it.requestId == requestId }
            }
            onStateChanged()
        }
    }

    private fun rejectHostKeyRequestsForSession(sessionId: String) {
        _hostKeyVerificationRequests.value
            .filter { it.sessionId == sessionId }
            .map(HostKeyVerificationRequest::requestId)
            .forEach { respondHostKeyVerification(it, false) }
    }

    private fun updateSession(
        id: String,
        transform: (TerminalSessionSnapshot) -> TerminalSessionSnapshot,
    ) {
        _sessions.update { sessions ->
            sessions.map { session ->
                if (session.id == id) transform(session) else session
            }
        }
        onStateChanged()
    }

    private companion object {
        const val HOST_KEY_PROMPT_TIMEOUT_MS = 120_000L
    }
}
