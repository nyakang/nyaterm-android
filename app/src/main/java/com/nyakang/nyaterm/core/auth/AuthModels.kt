package com.nyakang.nyaterm.core.auth

enum class SshAuthMode {
    PASSWORD,
    PUBLIC_KEY,
    AGENT,
    NONE,
}

enum class PasswordSource {
    ACCOUNT,
    CONNECTION,
    PROMPT,
}

enum class SecretType {
    ACCOUNT_PASSWORD,
    CONNECTION_PASSWORD,
    PRIVATE_KEY,
    KEY_PASSPHRASE,
    SSH_CERTIFICATE,
    OTP_SECRET,
    TERMINAL_CREDENTIAL_PASSWORD,
    AGENT_API_KEY,
}

enum class OtpType {
    TOTP,
    HOTP,
}

enum class OtpAlgorithm {
    SHA1,
    SHA256,
    SHA512,
}

@kotlinx.serialization.Serializable
data class SshAuthConfig(
    val mode: SshAuthMode = SshAuthMode.PASSWORD,
    val accountId: String? = null,
    val passwordSource: PasswordSource = PasswordSource.PROMPT,
    val connectionPasswordSecretId: String? = null,
    val keyId: String? = null,
    val otpId: String? = null,
    val autoFillOtp: Boolean = false,
    val allowRuntimePrompt: Boolean = true,
    val useAccountUsername: Boolean = true,
)

data class SavedAccount(
    val id: String,
    val name: String,
    val username: String,
    val passwordSecretId: String? = null,
)

data class SshKey(
    val id: String,
    val name: String,
    val privateKeySecretId: String,
    val passphraseSecretId: String? = null,
    val certificateSecretId: String? = null,
    val publicKey: String? = null,
    val fingerprintSha256: String? = null,
)

data class OtpAccount(
    val id: String,
    val type: OtpType,
    val issuer: String,
    val username: String,
    val secretId: String,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Long = 30,
    val counter: Long = 0,
)

interface AuthMetadataSource {
    fun findAccount(id: String?): SavedAccount?
    fun findKey(id: String?): SshKey?
    fun findOtp(id: String?): OtpAccount?
}

interface OtpCounterStore {
    fun advanceHotp(id: String, expectedCounter: Long)
}

interface SecretReader {
    fun read(id: String, expectedType: SecretType? = null): ByteArray?
}

sealed interface ResolvedSshAuth {
    data object None : ResolvedSshAuth
    data object Agent : ResolvedSshAuth

    data class Password(
        val secret: ByteArray?,
        val allowRuntimePrompt: Boolean,
    ) : ResolvedSshAuth

    data class PublicKey(
        val privateKey: ByteArray,
        val passphrase: ByteArray?,
    ) : ResolvedSshAuth
}

data class ResolvedOtp(
    val id: String,
    val type: OtpType,
    val secret: ByteArray,
    val algorithm: OtpAlgorithm,
    val digits: Int,
    val periodSeconds: Long,
    val counter: Long,
    val onAccepted: (() -> Unit)? = null,
)

data class ResolvedSshIdentity(
    val username: String,
    val auth: ResolvedSshAuth,
    val otp: ResolvedOtp? = null,
)

internal fun ResolvedSshIdentity.copySensitive(): ResolvedSshIdentity =
    ResolvedSshIdentity(
        username = username,
        auth = when (val currentAuth = auth) {
            ResolvedSshAuth.None -> ResolvedSshAuth.None
            ResolvedSshAuth.Agent -> ResolvedSshAuth.Agent
            is ResolvedSshAuth.Password -> currentAuth.copy(
                secret = currentAuth.secret?.copyOf(),
            )
            is ResolvedSshAuth.PublicKey -> currentAuth.copy(
                privateKey = currentAuth.privateKey.copyOf(),
                passphrase = currentAuth.passphrase?.copyOf(),
            )
        },
        otp = otp?.copy(secret = otp.secret.copyOf()),
    )

internal fun ResolvedSshIdentity.clearSensitiveData() {
    when (val currentAuth = auth) {
        ResolvedSshAuth.None,
        ResolvedSshAuth.Agent,
        -> Unit

        is ResolvedSshAuth.Password -> {
            currentAuth.secret?.fill(0)
        }

        is ResolvedSshAuth.PublicKey -> {
            currentAuth.privateKey.fill(0)
            currentAuth.passphrase?.fill(0)
        }
    }
    otp?.secret?.fill(0)
}
