package com.nyakang.nyaterm.core.auth

import com.nyakang.nyaterm.core.host.HostProfile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshAuthResolverTest {
    @Test
    fun explicitConnectionUsernameStillUsesLinkedAccountPassword() {
        val account = SavedAccount("account", "Account", "account-user", "secret")
        val resolver = resolver(
            accounts = listOf(account),
            secrets = mapOf(secretKey("secret", SecretType.ACCOUNT_PASSWORD) to "password".toByteArray()),
        )
        val identity = resolver.resolve(host(
            username = "connection-user",
            auth = SshAuthConfig(
                accountId = account.id,
                passwordSource = PasswordSource.ACCOUNT,
                useAccountUsername = false,
            ),
        ))
        assertEquals("connection-user", identity.username)
        assertArrayEquals("password".toByteArray(), (identity.auth as ResolvedSshAuth.Password).secret)
    }

    @Test
    fun accountPasswordUsesAccountUsernameAndSecret() {
        val account = SavedAccount(
            id = "account-1",
            name = "Production",
            username = "root",
            passwordSecretId = "account-secret",
        )
        val resolver = resolver(
            accounts = listOf(account),
            secrets = mapOf(
                secretKey("account-secret", SecretType.ACCOUNT_PASSWORD) to
                    "account-password".toByteArray(),
            ),
        )
        val host = host(
            username = "fallback",
            auth = SshAuthConfig(
                mode = SshAuthMode.PASSWORD,
                accountId = account.id,
                passwordSource = PasswordSource.ACCOUNT,
            ),
        )

        val resolved = resolver.resolve(host)
        val auth = resolved.auth as ResolvedSshAuth.Password

        assertEquals("root", resolved.username)
        assertArrayEquals("account-password".toByteArray(), auth.secret)
        assertTrue(auth.allowRuntimePrompt)
    }

    @Test
    fun connectionPasswordUsesHostUsername() {
        val resolver = resolver(
            secrets = mapOf(
                secretKey("host-secret", SecretType.CONNECTION_PASSWORD) to
                    "host-password".toByteArray(),
            ),
        )
        val host = host(
            username = "ubuntu",
            auth = SshAuthConfig(
                mode = SshAuthMode.PASSWORD,
                passwordSource = PasswordSource.CONNECTION,
                connectionPasswordSecretId = "host-secret",
            ),
        )

        val resolved = resolver.resolve(host)
        val auth = resolved.auth as ResolvedSshAuth.Password

        assertEquals("ubuntu", resolved.username)
        assertArrayEquals("host-password".toByteArray(), auth.secret)
    }

    @Test
    fun promptPasswordDoesNotResolveSecret() {
        val resolver = resolver()
        val host = host(
            username = "",
            auth = SshAuthConfig(
                mode = SshAuthMode.PASSWORD,
                passwordSource = PasswordSource.PROMPT,
                allowRuntimePrompt = true,
            ),
        )

        val resolved = resolver.resolve(host)
        val auth = resolved.auth as ResolvedSshAuth.Password

        assertEquals("root", resolved.username)
        assertNull(auth.secret)
        assertTrue(auth.allowRuntimePrompt)
    }

    @Test
    fun publicKeyResolvesPrivateKeyAndPassphrase() {
        val key = SshKey(
            id = "key-1",
            name = "Production Ed25519",
            privateKeySecretId = "private-key",
            passphraseSecretId = "passphrase",
        )
        val resolver = resolver(
            keys = listOf(key),
            secrets = mapOf(
                secretKey("private-key", SecretType.PRIVATE_KEY) to
                    "PRIVATE".toByteArray(),
                secretKey("passphrase", SecretType.KEY_PASSPHRASE) to
                    "PASSPHRASE".toByteArray(),
            ),
        )
        val host = host(
            username = "git",
            auth = SshAuthConfig(
                mode = SshAuthMode.PUBLIC_KEY,
                keyId = key.id,
            ),
        )

        val resolved = resolver.resolve(host)
        val auth = resolved.auth as ResolvedSshAuth.PublicKey

        assertEquals("git", resolved.username)
        assertArrayEquals("PRIVATE".toByteArray(), auth.privateKey)
        assertArrayEquals("PASSPHRASE".toByteArray(), auth.passphrase)
    }

    @Test
    fun noneAuthenticationDoesNotReadSecrets() {
        val resolver = resolver()
        val resolved = resolver.resolve(
            host(
                username = "anonymous",
                auth = SshAuthConfig(mode = SshAuthMode.NONE),
            )
        )

        assertEquals("anonymous", resolved.username)
        assertEquals(ResolvedSshAuth.None, resolved.auth)
    }

    @Test
    fun configuredOtpIsResolvedFromSecretStore() {
        val otp = OtpAccount(
            id = "otp-1",
            type = OtpType.TOTP,
            issuer = "NyaTerm",
            username = "root",
            secretId = "otp-secret",
            algorithm = OtpAlgorithm.SHA1,
            digits = 6,
            periodSeconds = 30,
        )
        val resolver = resolver(
            otps = listOf(otp),
            secrets = mapOf(
                secretKey("otp-secret", SecretType.OTP_SECRET) to
                    "JBSWY3DPEHPK3PXP".toByteArray(),
            ),
        )
        val resolved = resolver.resolve(
            host(
                username = "root",
                auth = SshAuthConfig(
                    mode = SshAuthMode.NONE,
                    otpId = otp.id,
                    autoFillOtp = true,
                ),
            )
        )

        assertEquals("otp-1", resolved.otp?.id)
        assertArrayEquals("JBSWY3DPEHPK3PXP".toByteArray(), resolved.otp?.secret)
    }

    private fun resolver(
        accounts: List<SavedAccount> = emptyList(),
        keys: List<SshKey> = emptyList(),
        otps: List<OtpAccount> = emptyList(),
        secrets: Map<String, ByteArray> = emptyMap(),
    ): SshAuthResolver = SshAuthResolver(
        repository = FakeMetadataSource(accounts, keys, otps),
        secretStore = FakeSecretReader(secrets),
    )

    private fun host(
        username: String,
        auth: SshAuthConfig,
    ): HostProfile = HostProfile(
        id = "host-1",
        name = "Test",
        hostname = "example.com",
        username = username,
        auth = auth,
    )

    private fun secretKey(id: String, type: SecretType): String = "$id|${type.name}"

    private class FakeMetadataSource(
        accounts: List<SavedAccount>,
        keys: List<SshKey>,
        otps: List<OtpAccount>,
    ) : AuthMetadataSource {
        private val accountsById = accounts.associateBy(SavedAccount::id)
        private val keysById = keys.associateBy(SshKey::id)
        private val otpsById = otps.associateBy(OtpAccount::id)

        override fun findAccount(id: String?): SavedAccount? = id?.let(accountsById::get)

        override fun findKey(id: String?): SshKey? = id?.let(keysById::get)

        override fun findOtp(id: String?): OtpAccount? = id?.let(otpsById::get)
    }

    private class FakeSecretReader(
        private val secrets: Map<String, ByteArray>,
    ) : SecretReader {
        override fun read(id: String, expectedType: SecretType?): ByteArray? =
            expectedType?.let { secrets[secretKeyStatic(id, it)] }?.copyOf()
    }

    companion object {
        private fun secretKeyStatic(id: String, type: SecretType): String = "$id|${type.name}"
    }
}
