package com.nyakang.nyaterm.core.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NyaBackupEncryptionTest {
    private val password = "备份-fixture-password"

    @Test
    fun readsIndependentGpuiAndBothLegacyVectorsIncludingUtf8AndTrimmedPasswords() {
        for (name in listOf("gpui-v2", "nyaterm-v1", "dragonfly-v1")) {
            assertArrayEquals(
                "independent snapshot encryption vector".toByteArray(),
                NyaBackupEncryption.decrypt(vector(name), " $password \n"),
            )
            assertError(NyaBackupImportError.WRONG_PASSWORD) {
                NyaBackupEncryption.decrypt(vector(name), "incorrect")
            }
        }
    }

    @Test
    fun authenticatesSaltNonceCiphertextAndTag() {
        val original = vector("gpui-v2")
        for (offset in listOf(22, 38, 50, original.lastIndex)) {
            val damaged = original.copyOf()
            damaged[offset] = (damaged[offset].toInt() xor 1).toByte()
            assertError(NyaBackupImportError.WRONG_PASSWORD) {
                NyaBackupEncryption.decrypt(damaged, password)
            }
        }
    }

    @Test
    fun rejectsUnknownVersionAndUntrustedKdfCostsBeforeAllocating() {
        val original = vector("gpui-v2")
        for (offset in 8..21) {
            val damaged = original.copyOf()
            damaged[offset] = 255.toByte()
            assertError(NyaBackupImportError.INVALID_FILE) {
                NyaBackupEncryption.decrypt(damaged, password)
            }
        }
    }

    @Test
    fun rejectsTruncatedEnvelopeAndBlankPassword() {
        val original = vector("gpui-v2")
        for (length in listOf(0, 7, 8, 27, 28, 49, 50, 65)) {
            assertError(NyaBackupImportError.INVALID_FILE) {
                NyaBackupEncryption.decrypt(original.copyOf(length), password)
            }
        }
        assertError(NyaBackupImportError.INVALID_FILE) {
            NyaBackupEncryption.decrypt(original, " \n")
        }
    }

    private fun vector(name: String): ByteArray =
        javaClass.getResourceAsStream("/backup/$name.bin")!!.use { it.readBytes() }

    private fun assertError(reason: NyaBackupImportError, block: () -> Unit) {
        assertEquals(reason, assertThrows(NyaBackupImportException::class.java, block).reason)
    }
}
