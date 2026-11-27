package com.nyakang.nyaterm.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jcraft.jsch.JSch
import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.KnownHostRepository
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpGenerator
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshAuthResolver
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.backup.NyaBackupAuthInstaller
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.backup.NyaBackupImporter
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.HostRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NyaTermWorkspaceState(
    val hosts: List<HostProfile> = emptyList(),
    val categories: List<String> = emptyList(),
    val savedAccounts: List<SavedAccount> = emptyList(),
    val sshKeys: List<SshKey> = emptyList(),
    val otpAccounts: List<OtpAccount> = emptyList(),
    val knownHosts: List<KnownHostRecord> = emptyList(),
    val hostsReady: Boolean = false,
)

class NyaTermWorkspaceViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val hostRepository = HostRepository(appContext)
    private val authRepository = AuthRepository(appContext)
    private val secretStore = SecretStore(appContext)
    private val authResolver = SshAuthResolver(authRepository, secretStore, authRepository)
    private val backupAuthInstaller = NyaBackupAuthInstaller(authRepository, secretStore)
    private val knownHostRepository = KnownHostRepository(appContext)
    private val backupImporter = NyaBackupImporter(appContext)

    private val _state = MutableStateFlow(NyaTermWorkspaceState())
    val state: StateFlow<NyaTermWorkspaceState> = _state.asStateFlow()

    @Volatile
    private var loadStarted = false

    suspend fun ensureLoaded() {
        if (loadStarted) return
        loadStarted = true
        val loaded = withContext(Dispatchers.IO) {
            val hostSnapshot = hostRepository.loadSnapshot()
            NyaTermWorkspaceState(
                hosts = hostSnapshot.hosts,
                categories = hostSnapshot.categories,
                savedAccounts = authRepository.loadAccounts(),
                sshKeys = authRepository.loadKeys(),
                otpAccounts = authRepository.loadOtpAccounts(),
                knownHosts = knownHostRepository.list(),
                hostsReady = true,
            )
        }
        _state.value = loaded
    }

    fun recordConnection(hostId: String) {
        _state.update { current ->
            current.copy(hosts = current.hosts.map { host -> if (host.id == hostId) host.copy(lastConnectedAt = System.currentTimeMillis()) else host })
        }
        viewModelScope.launch(Dispatchers.IO) { hostRepository.save(_state.value.hosts) }
    }

    fun saveHost(host: HostProfile) {
        val updatedHosts = _state.value.hosts.filterNot { it.id == host.id } + host
        _state.update { it.copy(hosts = updatedHosts, hostsReady = true) }
        viewModelScope.launch(Dispatchers.IO) {
            hostRepository.save(updatedHosts)
        }
    }

    fun saveHostFromEditor(host: HostProfile, connectionPassword: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val previousHost = _state.value.hosts.firstOrNull { it.id == host.id }
            val previousSecretId = previousHost?.auth?.connectionPasswordSecretId
            val usesConnectionPassword = host.auth.mode == SshAuthMode.PASSWORD &&
                host.auth.passwordSource == PasswordSource.CONNECTION
            var passwordBytes: ByteArray? = null

            try {
                val connectionPasswordSecretId = if (usesConnectionPassword) {
                    if (!connectionPassword.isNullOrEmpty()) {
                        val bytes = connectionPassword.toByteArray(Charsets.UTF_8)
                        passwordBytes = bytes
                        secretStore.put(
                            SecretType.CONNECTION_PASSWORD,
                            bytes,
                        )
                    } else {
                        previousSecretId ?: host.auth.connectionPasswordSecretId
                    }
                } else {
                    null
                }

                if (usesConnectionPassword && connectionPasswordSecretId == null) {
                    return@launch
                }

                val securedHost = host.copy(
                    auth = host.auth.copy(
                        connectionPasswordSecretId = connectionPasswordSecretId,
                    )
                )
                val updatedHosts = _state.value.hosts.filterNot { it.id == securedHost.id } +
                    securedHost

                _state.update { it.copy(hosts = updatedHosts, hostsReady = true) }
                hostRepository.save(updatedHosts)

                if (previousSecretId != null &&
                    previousSecretId != connectionPasswordSecretId &&
                    updatedHosts.none {
                        it.auth.connectionPasswordSecretId == previousSecretId
                    }
                ) {
                    secretStore.delete(previousSecretId)
                }
            } finally {
                passwordBytes?.fill(0)
            }
        }
    }

    fun applyAutoDetectedHostIcon(hostId: String, iconKey: String) {
        val currentHost = _state.value.hosts.firstOrNull { it.id == hostId } ?: return
        if (!currentHost.iconAutoDetect || currentHost.icon == iconKey) return

        _state.update { state ->
            state.copy(
                hosts = state.hosts.map { host ->
                    if (host.id == hostId && host.iconAutoDetect) {
                        host.copy(icon = iconKey)
                    } else {
                        host
                    }
                },
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            hostRepository.save(_state.value.hosts)
        }
    }

    fun replaceHosts(hosts: List<HostProfile>) {
        _state.update { it.copy(hosts = hosts, hostsReady = true) }
        viewModelScope.launch(Dispatchers.IO) {
            hostRepository.save(hosts)
        }
    }

    fun replaceCategories(categories: List<String>) {
        _state.update { it.copy(categories = categories) }
        viewModelScope.launch(Dispatchers.IO) {
            hostRepository.saveCategories(categories)
        }
    }

    suspend fun previewBackup(uri: Uri, masterPassword: String): NyaBackupImportResult =
        backupImporter.importHosts(uri, masterPassword)

    suspend fun exportBackup(uri: Uri, password: String) =
        com.nyakang.nyaterm.core.backup.NyaBackupExporter(appContext).export(uri, password)

    suspend fun applyBackup(imported: NyaBackupImportResult, mode: com.nyakang.nyaterm.core.backup.BackupMergeMode) {
        val current = _state.value
        val prepared = com.nyakang.nyaterm.core.backup.prepareBackupImport(imported, current.hosts, mode, current.savedAccounts)
        val merge = mode != com.nyakang.nyaterm.core.backup.BackupMergeMode.REPLACE_ALL
        val installed = withContext(Dispatchers.IO) {
            val categories = ((if (merge) current.categories else emptyList()) + imported.categories).distinct()
            val result = backupAuthInstaller.install(prepared, merge) { hosts ->
                try { hostRepository.saveImportedSnapshot((if (merge) current.hosts else emptyList()) + hosts, categories) }
                catch (error: Exception) {
                    hostRepository.saveImportedSnapshot(current.hosts, current.categories)
                    throw error
                }
            }
            if (!merge) {
                val obsoleteSecrets = current.hosts.mapNotNull { it.auth.connectionPasswordSecretId } +
                    current.savedAccounts.mapNotNull { it.passwordSecretId } +
                    current.sshKeys.flatMap { listOfNotNull(it.privateKeySecretId, it.passphraseSecretId, it.certificateSecretId) } +
                    current.otpAccounts.map { it.secretId }
                obsoleteSecrets.distinct().forEach { runCatching { secretStore.delete(it) } }
            }
            NyaTermWorkspaceState(
                hosts = (if (merge) current.hosts else emptyList()) + result.hosts, categories = categories,
                savedAccounts = authRepository.loadAccounts(), sshKeys = authRepository.loadKeys(),
                otpAccounts = authRepository.loadOtpAccounts(), knownHosts = knownHostRepository.list(), hostsReady = true,
            )
        }
        _state.value = installed
    }

    suspend fun resolveHostIdentity(host: HostProfile): ResolvedSshIdentity =
        withContext(Dispatchers.IO) {
            authResolver.resolve(host)
        }

    suspend fun saveAccount(
        existing: SavedAccount?,
        name: String,
        username: String,
        password: String,
    ) {
        val updated = withContext(Dispatchers.IO) {
            val current = authRepository.loadAccounts()
            var passwordSecretId = existing?.passwordSecretId
            if (password.isNotEmpty()) {
                existing?.passwordSecretId?.let(secretStore::delete)
                passwordSecretId = secretStore.put(
                    SecretType.ACCOUNT_PASSWORD,
                    password.toByteArray(Charsets.UTF_8),
                )
            }
            val account = SavedAccount(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = name,
                username = username,
                passwordSecretId = passwordSecretId,
            )
            (current.filterNot { it.id == account.id } + account).also {
                authRepository.replaceAccounts(it)
            }
        }
        _state.update { it.copy(savedAccounts = updated) }
    }

    suspend fun deleteAccount(account: SavedAccount) {
        val currentState = _state.value
        val updatedHosts = currentState.hosts.map { host ->
            if (host.auth.accountId == account.id) {
                host.copy(
                    auth = host.auth.copy(
                        accountId = null,
                        passwordSource = PasswordSource.PROMPT,
                    )
                )
            } else {
                host
            }
        }
        val updatedAccounts = withContext(Dispatchers.IO) {
            account.passwordSecretId?.let(secretStore::delete)
            val next = authRepository.loadAccounts().filterNot { it.id == account.id }
            authRepository.replaceAccounts(next)
            hostRepository.save(updatedHosts)
            next
        }
        _state.update {
            it.copy(
                hosts = updatedHosts,
                savedAccounts = updatedAccounts,
            )
        }
    }

    suspend fun addKey(
        name: String,
        privateKeyText: String,
        passphraseText: String,
    ): Boolean {
        val saved = withContext(Dispatchers.IO) {
            val privateKeyBytes = privateKeyText.toByteArray(Charsets.UTF_8)
            val passphraseBytes = passphraseText
                .takeIf(String::isNotEmpty)
                ?.toByteArray(Charsets.UTF_8)
            try {
                JSch().addIdentity(
                    "nyaterm-validation",
                    privateKeyBytes,
                    null,
                    passphraseBytes,
                )
                val privateKeySecretId = secretStore.put(
                    SecretType.PRIVATE_KEY,
                    privateKeyBytes,
                )
                val passphraseSecretId = passphraseBytes?.let {
                    secretStore.put(SecretType.KEY_PASSPHRASE, it)
                }
                val key = SshKey(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    privateKeySecretId = privateKeySecretId,
                    passphraseSecretId = passphraseSecretId,
                )
                authRepository.replaceKeys(authRepository.loadKeys() + key)
                true
            } catch (_: Throwable) {
                false
            } finally {
                privateKeyBytes.fill(0)
                passphraseBytes?.fill(0)
            }
        }
        if (saved) {
            val keys = withContext(Dispatchers.IO) { authRepository.loadKeys() }
            _state.update { it.copy(sshKeys = keys) }
        }
        return saved
    }

    suspend fun deleteKey(key: SshKey) {
        val currentState = _state.value
        val updatedHosts = currentState.hosts.map { host ->
            if (host.auth.keyId == key.id) {
                host.copy(
                    auth = SshAuthConfig(
                        mode = SshAuthMode.PASSWORD,
                        passwordSource = PasswordSource.PROMPT,
                    )
                )
            } else {
                host
            }
        }
        val updatedKeys = withContext(Dispatchers.IO) {
            secretStore.delete(key.privateKeySecretId)
            key.passphraseSecretId?.let(secretStore::delete)
            key.certificateSecretId?.let(secretStore::delete)
            val next = authRepository.loadKeys().filterNot { it.id == key.id }
            authRepository.replaceKeys(next)
            hostRepository.save(updatedHosts)
            next
        }
        _state.update {
            it.copy(
                hosts = updatedHosts,
                sshKeys = updatedKeys,
            )
        }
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
    ): Boolean {
        val saved = withContext(Dispatchers.IO) {
            if (secret.isNotEmpty() && !OtpGenerator.isValidBase32(secret)) {
                false
            } else {
                val current = authRepository.loadOtpAccounts()
                var secretId = existing?.secretId
                if (secret.isNotEmpty()) {
                    existing?.secretId?.let(secretStore::delete)
                    secretId = secretStore.put(
                        SecretType.OTP_SECRET,
                        secret.toByteArray(Charsets.US_ASCII),
                    )
                }
                if (secretId == null) {
                    false
                } else {
                    val entry = OtpAccount(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        type = type,
                        issuer = issuer,
                        username = username,
                        secretId = secretId,
                        algorithm = algorithm,
                        digits = digits.coerceIn(6, 8),
                        periodSeconds = period.coerceAtLeast(1L),
                        counter = counter.coerceAtLeast(0L),
                    )
                    authRepository.replaceOtpAccounts(
                        current.filterNot { it.id == entry.id } + entry
                    )
                    true
                }
            }
        }
        if (saved) {
            val otpAccounts = withContext(Dispatchers.IO) {
                authRepository.loadOtpAccounts()
            }
            _state.update { it.copy(otpAccounts = otpAccounts) }
        }
        return saved
    }

    suspend fun deleteOtp(otp: OtpAccount) {
        val currentState = _state.value
        val updatedHosts = currentState.hosts.map { host ->
            if (host.auth.otpId == otp.id) {
                host.copy(
                    auth = host.auth.copy(
                        otpId = null,
                        autoFillOtp = false,
                    )
                )
            } else {
                host
            }
        }
        val updatedOtp = withContext(Dispatchers.IO) {
            secretStore.delete(otp.secretId)
            val next = authRepository.loadOtpAccounts().filterNot { it.id == otp.id }
            authRepository.replaceOtpAccounts(next)
            hostRepository.save(updatedHosts)
            next
        }
        _state.update {
            it.copy(
                hosts = updatedHosts,
                otpAccounts = updatedOtp,
            )
        }
    }

    suspend fun deleteKnownHost(knownHost: KnownHostRecord) {
        val knownHosts = withContext(Dispatchers.IO) {
            knownHostRepository.remove(knownHost.hostIdentifier)
            knownHostRepository.list()
        }
        _state.update { it.copy(knownHosts = knownHosts) }
    }

    suspend fun clearKnownHosts() {
        withContext(Dispatchers.IO) {
            knownHostRepository.clear()
        }
        _state.update { it.copy(knownHosts = emptyList()) }
    }
}
