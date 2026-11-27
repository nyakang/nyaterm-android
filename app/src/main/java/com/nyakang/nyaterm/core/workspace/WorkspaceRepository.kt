package com.nyakang.nyaterm.core.workspace

import android.content.Context
import android.net.Uri
import com.nyakang.nyaterm.core.auth.*
import com.nyakang.nyaterm.core.backup.*
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.HostRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Application-owned writer. Every operation reads the latest committed snapshot. */
class WorkspaceRepository(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = RepositoryQueue(scope)
    private val hosts = HostRepository(appContext)
    private val auth = AuthRepository(appContext)
    private val secrets = SecretStore(appContext)
    private val knownHosts = KnownHostRepository(appContext)
    private val resolver = SshAuthResolver(auth, secrets, auth)
    private val _state = MutableStateFlow(WorkspaceState())
    val state = _state.asStateFlow()
    private val credentials = WorkspaceCredentials(_state, auth, secrets, hosts, knownHosts)
    private val backup = WorkspaceBackup(_state, auth, secrets, hosts, knownHosts)

    private fun load(): WorkspaceState {
        val snapshot = hosts.loadSnapshot()
        return WorkspaceState(
            hosts = snapshot.hosts,
            categories = snapshot.categories,
            savedAccounts = auth.loadAccounts(),
            sshKeys = auth.loadKeys(),
            otpAccounts = auth.loadOtpAccounts(),
            knownHosts = knownHosts.list(),
            hostsReady = true,
        )
    }

    private fun <T> submit(action: suspend () -> T): Deferred<T> = queue.submit {
        try {
            if (!_state.value.hostsReady) _state.value = load()
            action()
        } catch (error: Exception) {
            // Reflect any durable partial operation without hiding its failure.
            val latest = runCatching { load() }.getOrDefault(_state.value)
            _state.value = latest.copy(errorMessage = error.message ?: error.javaClass.simpleName)
            throw error
        }
    }

    suspend fun ensureLoaded() {
        submit {}.await()
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun saveHosts(next: List<HostProfile>) {
        requireValidJumpHosts(next)
        hosts.save(next)
        _state.update { it.copy(hosts = next) }
    }

    fun recordConnection(hostId: String) {
        submit {
            saveHosts(
                _state.value.hosts.map {
                    if (it.id == hostId) it.copy(lastConnectedAt = System.currentTimeMillis())
                    else it
                }
            )
        }
    }

    fun saveHost(
        host: HostProfile,
        base: HostProfile? = _state.value.hosts.firstOrNull { it.id == host.id },
    ) {
        submit {
            val latest = _state.value.hosts
            val merged = mergeHostEdit(base, host, latest.firstOrNull { it.id == host.id })
            saveHosts(latest.filterNot { it.id == host.id } + merged)
        }
    }

    fun saveHostFromEditor(host: HostProfile, password: String?) {
        submit {
            val previous = _state.value.hosts.firstOrNull { it.id == host.id }
            val usesPassword =
                host.auth.mode == SshAuthMode.PASSWORD &&
                    host.auth.passwordSource == PasswordSource.CONNECTION
            replaceSecret(
                previous = previous?.auth?.connectionPasswordSecretId,
                create = {
                    if (!usesPassword) null
                    else if (!password.isNullOrEmpty()) {
                        val bytes = password.toByteArray()
                        try {
                            secrets.put(SecretType.CONNECTION_PASSWORD, bytes)
                        } finally {
                            bytes.fill(0)
                        }
                    } else
                        previous?.auth?.connectionPasswordSecretId
                            ?: host.auth.connectionPasswordSecretId
                },
                commitReference = { id ->
                    check(!usesPassword || id != null) { "SSH password is required" }
                    val secured =
                        host.copy(
                            lastConnectedAt =
                                maxOf(host.lastConnectedAt, previous?.lastConnectedAt ?: 0),
                            icon =
                                if (host.iconAutoDetect && previous?.iconAutoDetect == true)
                                    previous.icon ?: host.icon
                                else host.icon,
                            favorite = previous?.favorite ?: host.favorite,
                            auth = host.auth.copy(connectionPasswordSecretId = id),
                        )
                    saveHosts(_state.value.hosts.filterNot { it.id == host.id } + secured)
                },
                delete = { id ->
                    if (_state.value.hosts.none { it.auth.connectionPasswordSecretId == id })
                        secrets.delete(id)
                },
            )
        }
    }

    fun applyAutoDetectedHostIcon(hostId: String, iconKey: String) {
        submit {
            saveHosts(
                _state.value.hosts.map {
                    if (it.id == hostId && it.iconAutoDetect) it.copy(icon = iconKey) else it
                }
            )
        }
    }

    fun replaceHosts(replacement: List<HostProfile>, base: List<HostProfile> = _state.value.hosts) {
        submit { saveHosts(mergeHostListEdit(base, replacement, _state.value.hosts)) }
    }

    fun replaceCategories(categories: List<String>) {
        submit {
            hosts.saveCategories(categories)
            _state.update { it.copy(categories = categories) }
        }
    }

    suspend fun previewBackup(uri: Uri, password: String) =
        NyaBackupImporter(appContext).importHosts(uri, password)

    suspend fun exportBackup(uri: Uri, password: String) {
        submit { NyaBackupExporter(appContext).export(uri, password) }.await()
    }

    suspend fun applyBackup(imported: NyaBackupImportResult, mode: BackupMergeMode) {
        submit { backup.applyBackup(imported, mode) }.await()
    }

    suspend fun resolveHostIdentity(host: HostProfile): ResolvedSshIdentity = submit {
        resolver.resolve(host)
    }.await()

    private suspend fun <T> reported(fallback: T, action: suspend () -> T): T =
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            fallback
        }

    suspend fun saveAccount(
        existing: SavedAccount?,
        name: String,
        username: String,
        password: String,
    ) {
        reported(Unit) {
            submit { credentials.saveAccount(existing, name, username, password) }.await()
        }
    }

    suspend fun deleteAccount(account: SavedAccount) {
        reported(Unit) { submit { credentials.deleteAccount(account) }.await() }
    }

    suspend fun addKey(name: String, privateKeyText: String, passphraseText: String): Boolean =
        submit {
            credentials.addKey(name, privateKeyText, passphraseText)
        }.await()

    suspend fun deleteKey(key: SshKey) {
        reported(Unit) { submit { credentials.deleteKey(key) }.await() }
    }

    suspend fun saveOtp(
        existing: OtpAccount?,
        type: OtpType,
        issuer: String,
        username: String,
        secret: String,
        algorithm: OtpAlgorithm,
        digits: Int,
        period: Long,
        counter: Long,
    ): Boolean =
        reported(false) {
            submit {
                    credentials.saveOtp(
                        existing,
                        type,
                        issuer,
                        username,
                        secret,
                        algorithm,
                        digits,
                        period,
                        counter,
                    )
                }
                .await()
        }

    suspend fun deleteOtp(otp: OtpAccount) {
        reported(Unit) { submit { credentials.deleteOtp(otp) }.await() }
    }

    suspend fun deleteKnownHost(host: KnownHostRecord) {
        reported(Unit) { submit { credentials.deleteKnownHost(host) }.await() }
    }

    suspend fun clearKnownHosts() {
        reported(Unit) { submit { credentials.clearKnownHosts() }.await() }
    }
}
