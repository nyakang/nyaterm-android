package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.diagnostics.*

import android.content.Context
import android.net.Uri
import com.nyakang.nyaterm.core.commands.*
import kotlinx.serialization.json.JsonPrimitive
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
    private val commands = QuickCommandRepository(appContext)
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
            quickCommands = commands.load(),
        )
    }

    private fun <T> submit(failureEvent: DiagnosticEvent = DiagnosticEvent.SAVE_FAILED, action: suspend () -> T): Deferred<T> = queue.submit {
        try {
            if (!_state.value.hostsReady) _state.value = load()
            action()
        } catch (error: Exception) {
            if (error !is CancellationException) Diagnostics.record(failureEvent, error = error)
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

    internal suspend fun updateForward(old: SavedForward?, new: SavedForward?) {
        submit { saveHosts(editSavedForward(_state.value.hosts, old, new)) }.await()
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
                            icon =
                                if (host.iconAutoDetect && previous?.iconAutoDetect == true)
                                    previous.icon ?: host.icon
                                else host.icon,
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

    suspend fun previewBackup(uri: Uri, password: String): NyaBackupImportResult {
        val operation = java.util.UUID.randomUUID().toString()
        Diagnostics.record(DiagnosticEvent.BACKUP_STARTED, operation)
        return try {
            NyaBackupImporter(appContext).importHosts(uri, password).also {
                Diagnostics.record(DiagnosticEvent.BACKUP_FINISHED, operation)
            }
        } catch (error: Exception) {
            if (error !is CancellationException) Diagnostics.record(DiagnosticEvent.BACKUP_FAILED, operation, error)
            throw error
        }
    }

    suspend fun exportBackup(uri: Uri, password: String) {
        submit(DiagnosticEvent.BACKUP_FAILED) {
            val operation = java.util.UUID.randomUUID().toString()
            Diagnostics.record(DiagnosticEvent.BACKUP_STARTED, operation)
            NyaBackupExporter(appContext).export(uri, password)
            Diagnostics.record(DiagnosticEvent.BACKUP_FINISHED, operation)
        }.await()
    }

    suspend fun applyBackup(imported: NyaBackupImportResult, mode: BackupMergeMode) {
        submit(DiagnosticEvent.BACKUP_FAILED) {
            Diagnostics.record(DiagnosticEvent.BACKUP_STARTED)
            val before = _state.value.quickCommands
            val next = imported.quickCommands?.let {
                if (mode == BackupMergeMode.REPLACE_ALL) it else mergeQuickCommands(before, it, imported.commandMergeMode)
            } ?: before
            // Persist commands first, roll back if host/credential installation fails.
            commands.save(next)
            try { backup.applyBackup(imported, mode) }
            catch (error: Exception) { commands.save(before); throw error }
            _state.update { it.copy(quickCommands = next) }
            Diagnostics.record(DiagnosticEvent.BACKUP_FINISHED)
        }.await()
    }

    suspend fun previewQuickCommands(uri: Uri, password: String) = NyaBackupImporter(appContext).importCommands(uri, password)

    private fun saveCommands(library: QuickCommandLibrary) {
        commands.save(library)
        _state.update { it.copy(quickCommands = library) }
    }

    suspend fun importQuickCommands(library: QuickCommandLibrary, mode: QuickCommandMergeMode) = submit {
        val before = _state.value.quickCommands
        val next = mergeQuickCommands(before, library, mode)
        saveCommands(next)
        next.commands.size - before.commands.size
    }.await()

    suspend fun saveQuickCommand(command: QuickCommand) = submit {
        val current = _state.value.quickCommands
        val existing = current.commands.firstOrNull { it.id == command.id }
        var edited = command.edit("updated_at" to JsonPrimitive(System.currentTimeMillis())).copy(lastUsedAt = existing?.lastUsedAt ?: command.lastUsedAt)
        existing?.fields?.get("use_count")?.let { edited = edited.edit("use_count" to it) }
        saveCommands(current.copy(commands = current.commands.filterNot { it.id == command.id } + edited))
    }.await()

    suspend fun deleteQuickCommand(id: String) = submit {
        val current = _state.value.quickCommands
        saveCommands(current.copy(commands = current.commands.filterNot { it.id == id }))
    }.await()

    suspend fun saveCommandCategory(category: QuickCommandCategory) = submit {
        val current = _state.value.quickCommands
        saveCommands(current.copy(categories = current.categories.filterNot { it.id == category.id } + category))
    }.await()

    suspend fun deleteCommandCategory(id: String) = submit { saveCommands(_state.value.quickCommands.deleteCategory(id)) }.await()

    fun recordQuickCommandUse(id: String) {
        submit {
            val current = _state.value.quickCommands
            saveCommands(current.copy(commands = current.commands.map {
                if (it.id != id) it else it.edit("use_count" to JsonPrimitive(
                    ((it.fields["use_count"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0) + 1
                )).copy(lastUsedAt = System.currentTimeMillis())
            }))
        }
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
