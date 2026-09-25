package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.PasswordSource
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
    fun install(result: NyaBackupImportResult): NyaBackupInstallResult {
        secretStore.clear()
        authRepository.clear()

        val accounts = result.accounts.map { imported ->
            val passwordSecretId = imported.password?.let { password ->
                secretStore.put(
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
            val privateKeySecretId = secretStore.put(
                type = SecretType.PRIVATE_KEY,
                value = imported.privateKey.toByteArray(Charsets.UTF_8),
            )
            val passphraseSecretId = imported.passphrase?.let { passphrase ->
                secretStore.put(
                    type = SecretType.KEY_PASSPHRASE,
                    value = passphrase.toByteArray(Charsets.UTF_8),
                )
            }
            val certificateSecretId = imported.certificate?.let { certificate ->
                secretStore.put(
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
            val secretId = secretStore.put(SecretType.OTP_SECRET, imported.secret.toByteArray(Charsets.UTF_8))
            OtpAccount(imported.id, imported.type, imported.issuer, imported.username, secretId, imported.algorithm, imported.digits, imported.periodSeconds, imported.counter)
        }

        authRepository.replaceAccounts(accounts)
        authRepository.replaceKeys(keys)
        authRepository.replaceOtpAccounts(otpAccounts)

        var connectionPasswordCount = 0
        val securedHosts = result.hosts.map { host ->
            val inlinePassword = result.passwordsByHostId[host.id]
            if (inlinePassword == null) {
                host
            } else {
                connectionPasswordCount += 1
                val secretId = secretStore.put(
                    type = SecretType.CONNECTION_PASSWORD,
                    value = inlinePassword.toByteArray(Charsets.UTF_8),
                )
                host.copy(
                    auth = host.auth.copy(
                        passwordSource = PasswordSource.CONNECTION,
                        connectionPasswordSecretId = secretId,
                    )
                )
            }
        }

        return NyaBackupInstallResult(
            hosts = securedHosts,
            restoredAccounts = accounts.size,
            restoredKeys = keys.size,
            restoredOtpAccounts = otpAccounts.size,
            restoredConnectionPasswords = connectionPasswordCount,
        )
    }
}
