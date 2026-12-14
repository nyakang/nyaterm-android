package com.nyakang.nyaterm.core.ssh

import com.nyakang.nyaterm.core.diagnostics.*

import android.content.Context
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.clearSensitiveData
import com.nyakang.nyaterm.core.auth.copySensitive
import com.nyakang.nyaterm.core.terminal.SshInteractiveAuth
import com.nyakang.nyaterm.core.terminal.TofuHostKeyRepository

/**
 * Creates authenticated SSH transports shared by terminal and remote-file features.
 *
 * Host-key verification deliberately stays on the existing TOFU/Known Hosts path;
 * callers only own the user-facing confirmation surface.
 */
internal class SshConnectionFactory(context: Context) {
    private val appContext = context.applicationContext

    suspend fun connect(
        host: String,
        port: Int,
        identity: ResolvedSshIdentity,
        connectionId: String,
        onHostKeyVerification: (KnownHostRecord) -> Boolean,
        jumpHostId: String? = null,
        visited: Set<String> = emptySet(),
    ): Session {
        val startedAt = System.nanoTime()
        Diagnostics.record(DiagnosticEvent.CONNECT_STARTED, connectionId, fields = mapOf(
            DiagnosticField.PORT to port.toLong(), DiagnosticField.HOPS to visited.size.toLong(),
        ))
        val connectionIdentity = identity.copySensitive()
        try {
            val hostKeyRepository = TofuHostKeyRepository(appContext)
            val jsch = JSch().apply {
                setHostKeyRepository(hostKeyRepository)
            }
            val passwordSecret = (connectionIdentity.auth as? ResolvedSshAuth.Password)?.secret
            val interactiveAuth = SshInteractiveAuth(
                username = connectionIdentity.username,
                password = passwordSecret,
                otp = connectionIdentity.otp,
                hostKeyRepository = hostKeyRepository,
                onHostKeyVerification = { record ->
                    Diagnostics.record(DiagnosticEvent.HOST_KEY_REQUESTED, connectionId)
                    onHostKeyVerification(record).also { accepted ->
                        Diagnostics.record(DiagnosticEvent.HOST_KEY_RESULT, connectionId,
                            fields = mapOf(DiagnosticField.ACCEPTED to if (accepted) 1L else 0L))
                    }
                },
            )
            val preferredAuthentications = when (val auth = connectionIdentity.auth) {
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
                            "nyaterm-$connectionId",
                            auth.privateKey,
                            null,
                            auth.passphrase,
                        )
                    } finally {
                        auth.privateKey.fill(0)
                        auth.passphrase?.fill(0)
                    }
                    if (connectionIdentity.otp == null) {
                        "publickey"
                    } else {
                        "publickey,keyboard-interactive"
                    }
                }
            }

            val session = jsch.getSession(connectionIdentity.username, host, port).apply {
                passwordSecret?.let(::setPassword)
                setUserInfo(interactiveAuth)
                setConfig("StrictHostKeyChecking", "ask")
                setConfig("kex", SAFE_KEX_ALGORITHMS)
                setConfig("PreferredAuthentications", preferredAuthentications)
                setConfig(
                    "enable_auth_none",
                    if (connectionIdentity.auth == ResolvedSshAuth.None) "yes" else "no",
                )
                setServerAliveInterval(SERVER_ALIVE_INTERVAL_MS)
                setServerAliveCountMax(SERVER_ALIVE_COUNT_MAX)
            }

            var proxy: JumpHostProxy? = null
            try {
                if (jumpHostId != null) {
                    Diagnostics.record(DiagnosticEvent.JUMP_STARTED, connectionId)
                    require(jumpHostId !in visited && visited.size < 4) { "Jump host cycle or chain exceeds four hops" }
                    val jumpHost = com.nyakang.nyaterm.core.host.HostRepository(appContext).load().firstOrNull { it.id == jumpHostId }
                        ?: error("Jump host was deleted")
                    val auth = com.nyakang.nyaterm.core.auth.AuthRepository(appContext)
                    val jumpIdentity = com.nyakang.nyaterm.core.auth.SshAuthResolver(auth, com.nyakang.nyaterm.core.auth.SecretStore(appContext), auth).resolve(jumpHost)
                    try {
                        val jump = connect(jumpHost.hostname, jumpHost.port, jumpIdentity, "$connectionId-jump", onHostKeyVerification, jumpHost.jumpHostId, visited + jumpHostId)
                        proxy = JumpHostProxy(jump)
                        session.setProxy(proxy)
                    } finally { jumpIdentity.clearSensitiveData() }
                } else {
                    // Only this hop opens a socket on the device.
                    requireLocalNetworkAccess(appContext, host)
                    session.setSocketFactory(AddressSocketFactory)
                }
                session.connect(CONNECT_TIMEOUT_MS)
                if (interactiveAuth.otpUsed) {
                    connectionIdentity.otp?.onAccepted?.invoke()
                }
                hostKeyRepository.commitPending()
                Diagnostics.record(DiagnosticEvent.AUTHENTICATED, connectionId, fields = Diagnostics.elapsedSince(startedAt))
                return session
            } catch (error: Throwable) {
                runCatching { session.disconnect() }
                runCatching { proxy?.close() }
                throw error
            }
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) {
                Diagnostics.record(DiagnosticEvent.CONNECT_CANCELED, connectionId)
            } else if (visited.isEmpty()) {
                Diagnostics.record(DiagnosticEvent.CONNECT_FAILED, connectionId, error, Diagnostics.elapsedSince(startedAt))
            }
            throw error
        } finally {
            connectionIdentity.clearSensitiveData()
        }
    }

    internal companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val SERVER_ALIVE_INTERVAL_MS = 15_000
        const val SERVER_ALIVE_COUNT_MAX = 3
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
