package com.nyakang.nyaterm.core.backup

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Matches nyaterm-core/portable_snapshot/encryption.rs, including authenticated headers. */
internal object NyaBackupEncryption {
    private val magic = "NYASNAP\u0000".toByteArray(Charsets.US_ASCII)
    private const val HEADER_BYTES = 50
    private const val MEMORY_KIB = 19 * 1024
    private const val ITERATIONS = 2
    private const val LANES = 1

    fun encrypt(plaintext: ByteArray, masterPassword: String): ByteArray {
        require(masterPassword.trim().length >= 12) { "Use at least 12 characters" }
        val random = java.security.SecureRandom()
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            .put(magic).put(2.toByte()).put(1.toByte()).putInt(MEMORY_KIB).putInt(ITERATIONS).putInt(LANES)
            .put(ByteArray(16).also(random::nextBytes)).put(ByteArray(12).also(random::nextBytes)).array()
        val password = masterPassword.trim().toByteArray(Charsets.UTF_8)
        val key = ByteArray(32)
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13).withMemoryAsKB(MEMORY_KIB)
            .withIterations(ITERATIONS).withParallelism(LANES).withSalt(header.copyOfRange(22, 38)).build()
        try {
            Argon2BytesGenerator().apply { init(params) }.generateBytes(password, key)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header, 38, 12))
            cipher.updateAAD(header)
            return header + cipher.doFinal(plaintext)
        } finally { password.fill(0); key.fill(0); params.clear() }
    }

    fun decrypt(envelope: ByteArray, masterPassword: String): ByteArray {
        val password = masterPassword.trim()
        if (password.isEmpty() || envelope.size < 28) invalidFile()
        if (envelope.take(magic.size).toByteArray().contentEquals(magic)) {
            return decryptVersioned(envelope, password)
        }
        // Both released key domains remain readable. Do not fall back here for
        // a recognized versioned envelope with an invalid header or password.
        for (prefix in listOf("nyaterm-cloud-snapshot-v1:", "dragonfly-cloud-snapshot-v1:")) {
            val key = MessageDigest.getInstance("SHA-256")
                .digest((prefix + password).toByteArray(Charsets.UTF_8))
            try {
                return decryptGcm(envelope, key, nonceOffset = 0, payloadOffset = 12)
            } catch (_: AEADBadTagException) {
                // Try the other legacy domain.
            } finally {
                key.fill(0)
            }
        }
        throw NyaBackupImportException(NyaBackupImportError.WRONG_PASSWORD)
    }

    private fun decryptVersioned(envelope: ByteArray, password: String): ByteArray {
        if (envelope.size < HEADER_BYTES + 16) invalidFile()
        if (envelope[8] != 2.toByte() || envelope[9] != 1.toByte()) invalidFile()
        val header = ByteBuffer.wrap(envelope).order(ByteOrder.LITTLE_ENDIAN)
        // Never allocate memory or perform work based on unchecked file parameters.
        if (header.getInt(10) != MEMORY_KIB || header.getInt(14) != ITERATIONS ||
            header.getInt(18) != LANES
        ) invalidFile()

        val key = ByteArray(32)
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withMemoryAsKB(MEMORY_KIB)
            .withIterations(ITERATIONS)
            .withParallelism(LANES)
            .withSalt(envelope.copyOfRange(22, 38))
            .build()
        try {
            Argon2BytesGenerator().apply { init(parameters) }.generateBytes(passwordBytes, key)
            return decryptGcm(envelope, key, nonceOffset = 38, payloadOffset = HEADER_BYTES)
        } catch (error: AEADBadTagException) {
            throw NyaBackupImportException(NyaBackupImportError.WRONG_PASSWORD, error)
        } finally {
            parameters.clear()
            passwordBytes.fill(0)
            key.fill(0)
        }
    }

    private fun decryptGcm(envelope: ByteArray, key: ByteArray, nonceOffset: Int, payloadOffset: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, envelope, nonceOffset, 12))
        if (payloadOffset == HEADER_BYTES) cipher.updateAAD(envelope, 0, HEADER_BYTES)
        return cipher.doFinal(envelope, payloadOffset, envelope.size - payloadOffset)
    }

    private fun invalidFile(): Nothing = throw NyaBackupImportException(NyaBackupImportError.INVALID_FILE)
}
