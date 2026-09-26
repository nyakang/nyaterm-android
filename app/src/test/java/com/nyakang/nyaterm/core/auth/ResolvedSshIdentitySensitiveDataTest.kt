package com.nyakang.nyaterm.core.auth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class ResolvedSshIdentitySensitiveDataTest {
    @Test
    fun clearingConnectionCopyDoesNotMutateOriginalPublicKeyIdentity() {
        val privateKey = "private-key-material".toByteArray()
        val passphrase = "secret-passphrase".toByteArray()
        val otpSecret = "otp-secret".toByteArray()
        val original = ResolvedSshIdentity(
            username = "root",
            auth = ResolvedSshAuth.PublicKey(
                privateKey = privateKey.copyOf(),
                passphrase = passphrase.copyOf(),
            ),
            otp = ResolvedOtp(
                id = "otp",
                type = OtpType.TOTP,
                secret = otpSecret.copyOf(),
                algorithm = OtpAlgorithm.SHA1,
                digits = 6,
                periodSeconds = 30,
                counter = 0,
            ),
        )

        val connectionCopy = original.copySensitive()
        val originalAuth = original.auth as ResolvedSshAuth.PublicKey
        val copiedAuth = connectionCopy.auth as ResolvedSshAuth.PublicKey

        assertNotSame(originalAuth.privateKey, copiedAuth.privateKey)
        assertNotSame(originalAuth.passphrase, copiedAuth.passphrase)
        assertNotSame(original.otp?.secret, connectionCopy.otp?.secret)

        connectionCopy.clearSensitiveData()

        assertArrayEquals(privateKey, originalAuth.privateKey)
        assertArrayEquals(passphrase, originalAuth.passphrase)
        assertArrayEquals(otpSecret, original.otp?.secret)
    }

    @Test
    fun clearingConnectionCopyDoesNotMutateOriginalPasswordIdentity() {
        val password = "runtime-password".toByteArray()
        val original = ResolvedSshIdentity(
            username = "root",
            auth = ResolvedSshAuth.Password(
                secret = password.copyOf(),
                allowRuntimePrompt = true,
            ),
        )

        val connectionCopy = original.copySensitive()
        connectionCopy.clearSensitiveData()

        val originalAuth = original.auth as ResolvedSshAuth.Password
        assertArrayEquals(password, originalAuth.secret)
    }
}
