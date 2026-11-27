package com.nyakang.nyaterm.core.workspace

import com.jcraft.jsch.JSch
import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.KnownHostRepository
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpGenerator
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal class WorkspaceCredentials(
    private val _state: MutableStateFlow<WorkspaceState>,
    private val authRepository: AuthRepository,
    private val secretStore: SecretStore,
    private val hostRepository: HostRepository,
    private val knownHostRepository: KnownHostRepository,
) {
    suspend fun saveAccount(
        existing: SavedAccount?,
        name: String,
        username: String,
        password: String,
    ) {
        val updated =
            withContext(Dispatchers.IO) {
                val current = authRepository.loadAccounts()
                val previous = existing?.let { entry ->
                    checkNotNull(current.firstOrNull { it.id == entry.id }) {
                        "Account was removed"
                    }
                }
                var updated = current
                com.nyakang.nyaterm.core.auth.replaceSecret(
                    previous = previous?.passwordSecretId,
                    create = {
                        if (password.isEmpty()) previous?.passwordSecretId
                        else {
                            val bytes = password.toByteArray(Charsets.UTF_8)
                            try {
                                secretStore.put(SecretType.ACCOUNT_PASSWORD, bytes)
                            } finally {
                                bytes.fill(0)
                            }
                        }
                    },
                    commitReference = { id ->
                        val account =
                            SavedAccount(
                                existing?.id ?: UUID.randomUUID().toString(),
                                name,
                                username,
                                id,
                            )
                        updated = current.filterNot { it.id == account.id } + account
                        authRepository.replaceAccounts(updated)
                    },
                    delete = secretStore::delete,
                )
                updated
            }
        _state.update { it.copy(savedAccounts = updated) }
    }

    suspend fun deleteAccount(account: SavedAccount) {
        val currentState = _state.value
        val updatedHosts =
            currentState.hosts.map { host ->
                if (host.auth.accountId == account.id) {
                    host.copy(
                        auth =
                            host.auth.copy(
                                accountId = null,
                                passwordSource = PasswordSource.PROMPT,
                            )
                    )
                } else {
                    host
                }
            }
        val updatedAccounts =
            withContext(Dispatchers.IO) {
                val next = authRepository.loadAccounts().filterNot { it.id == account.id }
                hostRepository.save(updatedHosts)
                authRepository.replaceAccounts(next)
                account.passwordSecretId?.let { runCatching { secretStore.delete(it) } }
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
        val saved =
            withContext(Dispatchers.IO) {
                val privateKeyBytes = privateKeyText.toByteArray(Charsets.UTF_8)
                val passphraseBytes =
                    passphraseText.takeIf(String::isNotEmpty)?.toByteArray(Charsets.UTF_8)
                try {
                    JSch()
                        .addIdentity(
                            "nyaterm-validation",
                            privateKeyBytes,
                            null,
                            passphraseBytes,
                        )
                    val privateKeySecretId =
                        secretStore.put(
                            SecretType.PRIVATE_KEY,
                            privateKeyBytes,
                        )
                    val passphraseSecretId = passphraseBytes?.let {
                        secretStore.put(SecretType.KEY_PASSPHRASE, it)
                    }
                    val key =
                        SshKey(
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
        val updatedHosts =
            currentState.hosts.map { host ->
                if (host.auth.keyId == key.id) {
                    host.copy(
                        auth =
                            SshAuthConfig(
                                mode = SshAuthMode.PASSWORD,
                                passwordSource = PasswordSource.PROMPT,
                            )
                    )
                } else {
                    host
                }
            }
        val updatedKeys =
            withContext(Dispatchers.IO) {
                val next = authRepository.loadKeys().filterNot { it.id == key.id }
                hostRepository.save(updatedHosts)
                authRepository.replaceKeys(next)
                listOfNotNull(
                        key.privateKeySecretId,
                        key.passphraseSecretId,
                        key.certificateSecretId,
                    )
                    .forEach { runCatching { secretStore.delete(it) } }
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
        val saved =
            withContext(Dispatchers.IO) {
                if (secret.isNotEmpty() && !OtpGenerator.isValidBase32(secret)) {
                    false
                } else {
                    val current = authRepository.loadOtpAccounts()
                    val previous = existing?.let { entry ->
                        checkNotNull(current.firstOrNull { it.id == entry.id }) {
                            "OTP account was removed"
                        }
                    }
                    if (secret.isEmpty() && previous == null) return@withContext false
                    com.nyakang.nyaterm.core.auth.replaceSecret(
                        previous = previous?.secretId,
                        create = {
                            if (secret.isEmpty()) previous?.secretId
                            else {
                                val bytes = secret.toByteArray(Charsets.US_ASCII)
                                try {
                                    secretStore.put(SecretType.OTP_SECRET, bytes)
                                } finally {
                                    bytes.fill(0)
                                }
                            }
                        },
                        commitReference = { id ->
                            val entry =
                                OtpAccount(
                                    id = previous?.id ?: UUID.randomUUID().toString(),
                                    type = type,
                                    issuer = issuer,
                                    username = username,
                                    secretId = checkNotNull(id),
                                    algorithm = algorithm,
                                    digits = digits.coerceIn(6, 8),
                                    periodSeconds = period.coerceAtLeast(1L),
                                    counter =
                                        if (existing != null && counter == existing.counter)
                                            previous!!.counter
                                        else counter.coerceAtLeast(0L),
                                )
                            authRepository.replaceOtpAccounts(
                                current.filterNot { it.id == entry.id } + entry
                            )
                        },
                        delete = secretStore::delete,
                    )
                    true
                }
            }
        if (saved) {
            val otpAccounts =
                withContext(Dispatchers.IO) {
                    authRepository.loadOtpAccounts()
                }
            _state.update { it.copy(otpAccounts = otpAccounts) }
        }
        return saved
    }

    suspend fun deleteOtp(otp: OtpAccount) {
        val currentState = _state.value
        val updatedHosts =
            currentState.hosts.map { host ->
                if (host.auth.otpId == otp.id) {
                    host.copy(
                        auth =
                            host.auth.copy(
                                otpId = null,
                                autoFillOtp = false,
                            )
                    )
                } else {
                    host
                }
            }
        val updatedOtp =
            withContext(Dispatchers.IO) {
                val next = authRepository.loadOtpAccounts().filterNot { it.id == otp.id }
                hostRepository.save(updatedHosts)
                authRepository.replaceOtpAccounts(next)
                runCatching { secretStore.delete(otp.secretId) }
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
        val knownHosts =
            withContext(Dispatchers.IO) {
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
