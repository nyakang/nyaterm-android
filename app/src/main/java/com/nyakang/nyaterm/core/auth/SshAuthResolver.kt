package com.nyakang.nyaterm.core.auth

import com.nyakang.nyaterm.core.host.HostProfile

class SshAuthResolver(
    private val repository: AuthMetadataSource,
    private val secretStore: SecretReader,
    private val otpCounterStore: OtpCounterStore? = null,
) {
    fun resolve(host: HostProfile): ResolvedSshIdentity {
        val account = repository.findAccount(host.auth.accountId)
        val username = account
            ?.takeIf { host.auth.useAccountUsername }
            ?.username
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: host.username.trim().takeIf(String::isNotEmpty)
            ?: DEFAULT_SSH_USER

        val auth = when (host.auth.mode) {
            SshAuthMode.NONE -> ResolvedSshAuth.None
            SshAuthMode.AGENT -> ResolvedSshAuth.Agent
            SshAuthMode.PASSWORD -> ResolvedSshAuth.Password(
                secret = resolvePassword(host.auth, account),
                allowRuntimePrompt = host.auth.allowRuntimePrompt,
            )
            SshAuthMode.PUBLIC_KEY -> {
                val key = repository.findKey(host.auth.keyId)
                    ?: throw IllegalStateException("SSH key is not configured")
                val privateKey = secretStore.read(
                    key.privateKeySecretId,
                    SecretType.PRIVATE_KEY,
                ) ?: throw IllegalStateException("SSH private key material is unavailable")
                val passphrase = key.passphraseSecretId?.let {
                    secretStore.read(it, SecretType.KEY_PASSPHRASE)
                }
                ResolvedSshAuth.PublicKey(
                    privateKey = privateKey,
                    passphrase = passphrase,
                )
            }
        }

        return ResolvedSshIdentity(
            username = username,
            auth = auth,
            otp = resolveOtp(host.auth),
        )
    }

    private fun resolvePassword(
        config: SshAuthConfig,
        account: SavedAccount?,
    ): ByteArray? = when (config.passwordSource) {
        PasswordSource.PROMPT -> null
        PasswordSource.CONNECTION -> config.connectionPasswordSecretId?.let {
            secretStore.read(it, SecretType.CONNECTION_PASSWORD)
        }
        PasswordSource.ACCOUNT -> account?.passwordSecretId?.let {
            secretStore.read(it, SecretType.ACCOUNT_PASSWORD)
        }
    }

    private fun resolveOtp(config: SshAuthConfig): ResolvedOtp? {
        if (!config.autoFillOtp) return null
        val entry = repository.findOtp(config.otpId) ?: return null
        val secret = secretStore.read(entry.secretId, SecretType.OTP_SECRET) ?: return null
        return ResolvedOtp(
            id = entry.id,
            type = entry.type,
            secret = secret,
            algorithm = entry.algorithm,
            digits = entry.digits,
            periodSeconds = entry.periodSeconds,
            counter = entry.counter,
            onAccepted = if (entry.type == OtpType.HOTP) {
                { otpCounterStore?.advanceHotp(entry.id, entry.counter) }
            } else {
                null
            },
        )
    }

    private companion object {
        const val DEFAULT_SSH_USER = "root"
    }
}
