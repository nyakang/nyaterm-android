package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile

data class NyaBackupInstallResult(
    val hosts: List<HostProfile>,
    val restoredAccounts: Int,
    val restoredKeys: Int,
    val restoredOtpAccounts: Int,
    val restoredConnectionPasswords: Int,
)

class NyaBackupAuthInstaller(
    private val authRepository: AuthRepository,
    private val secretStore: SecretStore,
) {
    fun install(result: NyaBackupImportResult, merge: Boolean = false, commitHosts: (List<HostProfile>) -> Unit = {}): NyaBackupInstallResult {
        val previousAccounts = authRepository.loadAccounts()
        val previousKeys = authRepository.loadKeys()
        val previousOtp = authRepository.loadOtpAccounts()
        val created = mutableListOf<String>()
        fun put(type: SecretType, value: ByteArray): String = try {
            secretStore.put(type, value).also(created::add)
        } finally { value.fill(0) }
        try {

        val accounts = result.accounts.map { imported ->
            val passwordSecretId = imported.password?.let { password ->
                put(
                    type = SecretType.ACCOUNT_PASSWORD,
                    value = password.toByteArray(Charsets.UTF_8),
                )
            }
            SavedAccount(
                id = imported.id,
                name = imported.name,
                username = imported.username,
                passwordSecretId = passwordSecretId,
            )
        }

        val keys = result.sshKeys.map { imported ->
            val privateKeySecretId = put(
                type = SecretType.PRIVATE_KEY,
                value = imported.privateKey.toByteArray(Charsets.UTF_8),
            )
            val passphraseSecretId = imported.passphrase?.let { passphrase ->
                put(
                    type = SecretType.KEY_PASSPHRASE,
                    value = passphrase.toByteArray(Charsets.UTF_8),
                )
            }
            val certificateSecretId = imported.certificate?.let { certificate ->
                put(
                    type = SecretType.SSH_CERTIFICATE,
                    value = certificate.toByteArray(Charsets.UTF_8),
                )
            }
            SshKey(
                id = imported.id,
                name = imported.name,
                privateKeySecretId = privateKeySecretId,
                passphraseSecretId = passphraseSecretId,
                certificateSecretId = certificateSecretId,
            )
        }

        val otpAccounts = result.otpAccounts.map { imported ->
            val secretId = put(SecretType.OTP_SECRET, imported.secret.toByteArray(Charsets.UTF_8))
            OtpAccount(imported.id, imported.type, imported.issuer, imported.username, secretId, imported.algorithm, imported.digits, imported.periodSeconds, imported.counter)
        }

        authRepository.replaceAccounts((if (merge) previousAccounts else emptyList()) + accounts)
        authRepository.replaceKeys((if (merge) previousKeys else emptyList()) + keys)
        authRepository.replaceOtpAccounts((if (merge) previousOtp else emptyList()) + otpAccounts)

        var connectionPasswordCount = 0
        val securedHosts = result.hosts.map { host ->
            val inlinePassword = result.passwordsByHostId[host.id]
            if (inlinePassword == null) {
                host
            } else {
                connectionPasswordCount += 1
                val secretId = put(
                    type = SecretType.CONNECTION_PASSWORD,
                    value = inlinePassword.toByteArray(Charsets.UTF_8),
                )
                host.copy(
                    auth = host.auth.copy(
                        connectionPasswordSecretId = secretId,
                    )
                )
            }
        }

        authRepository.flushImportedMetadata()
        commitHosts(securedHosts)
        return NyaBackupInstallResult(
            hosts = securedHosts,
            restoredAccounts = accounts.size,
            restoredKeys = keys.size,
            restoredOtpAccounts = otpAccounts.size,
            restoredConnectionPasswords = connectionPasswordCount,
        )
        } catch (error: Throwable) {
            authRepository.replaceAccounts(previousAccounts)
            authRepository.replaceKeys(previousKeys)
            authRepository.replaceOtpAccounts(previousOtp)
            authRepository.flushImportedMetadata()
            created.forEach(secretStore::delete)
            throw error
        }
    }
}
