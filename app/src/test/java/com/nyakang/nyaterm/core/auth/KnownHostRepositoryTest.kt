package com.nyakang.nyaterm.core.auth

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Test

class KnownHostRepositoryTest {
    @Test
    fun fromKeyBuildsStructuredFingerprintAndAlgorithm() {
        val algorithm = "ssh-ed25519".toByteArray(Charsets.US_ASCII)
        val key = ByteBuffer.allocate(4 + algorithm.size + 8)
            .putInt(algorithm.size)
            .put(algorithm)
            .putLong(123456789L)
            .array()

        val record = KnownHostRepository.fromKey(
            hostIdentifier = " Example.COM ",
            key = key,
            nowMs = 42L,
        )

        val expectedFingerprint = "SHA256:" + Base64.getEncoder()
            .withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(key))

        assertEquals("example.com", record.hostIdentifier)
        assertEquals("example.com", record.host)
        assertEquals(22, record.port)
        assertEquals("ssh-ed25519", record.keyType)
        assertEquals(Base64.getEncoder().encodeToString(key), record.publicKeyBase64)
        assertEquals(expectedFingerprint, record.fingerprintSha256)
        assertEquals(42L, record.firstSeenAtMs)
        assertEquals(42L, record.lastSeenAtMs)
    }

    @Test
    fun fromKeyParsesNonStandardPort() {
        val algorithm = "ssh-ed25519".toByteArray(Charsets.US_ASCII)
        val key = ByteBuffer.allocate(4 + algorithm.size + 8)
            .putInt(algorithm.size)
            .put(algorithm)
            .putLong(1L)
            .array()

        val record = KnownHostRepository.fromKey(
            hostIdentifier = "[Example.COM]:2222",
            key = key,
            nowMs = 1L,
        )

        assertEquals("[example.com]:2222", record.hostIdentifier)
        assertEquals("example.com", record.host)
        assertEquals(2222, record.port)
    }
}
