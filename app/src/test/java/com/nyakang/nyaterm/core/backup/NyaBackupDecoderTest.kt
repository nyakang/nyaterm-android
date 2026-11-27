package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.PasswordSource
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class NyaBackupDecoderTest {
    private val password = "test-backup-password"
    private val masterKey = ByteArray(32) { it.toByte() }

    @Test
    fun restoresCustomIconSessionsNullFieldsCredentialsAndAuthSources() {
        val result = NyaBackupDecoder().decode(backup(records()), password)
        assertEquals(3, result.hosts.size)
        assertEquals(1, result.skippedConnections)
        assertEquals(listOf("Root", "Root / Child"), result.categories)
        val accountHost = result.hosts[0]
        assertEquals("Root / Child", accountHost.category)
        assertNull(accountHost.icon)
        assertTrue(accountHost.iconAutoDetect)
        assertEquals("account", accountHost.auth.accountId)
        assertEquals(PasswordSource.ACCOUNT, accountHost.auth.passwordSource)
        assertFalse(accountHost.auth.useAccountUsername)
        assertEquals("account-password", result.accounts.single().password)
        assertEquals("private-key", result.sshKeys.single().privateKey)
        assertNull(result.sshKeys.single().certificate)
        assertEquals("key-passphrase", result.sshKeys.single().passphrase)
        assertEquals("JBSWY3DPEHPK3PXP", result.otpAccounts.single().secret)
        assertEquals("otp", accountHost.auth.otpId)
        assertEquals("key", result.hosts[1].auth.keyId)
        assertEquals(PasswordSource.CONNECTION, result.hosts[1].auth.passwordSource)
        assertEquals("inline-password", result.passwordsByHostId["inline"])
        // Explicit account selection wins even when a stale inline password exists.
        assertEquals(PasswordSource.ACCOUNT, result.hosts[2].auth.passwordSource)
    }

    @Test
    fun keepsLegacySessionsWithoutCustomIconsAndRawPayloadReadable() {
        val records = records().replace("\"custom_icons\":[],", "")
        val result = NyaBackupDecoder().decode(backup(records, zip = false), password)
        assertEquals(3, result.hosts.size)
    }

    @Test
    fun restoresGpuiPlaintextInlinePasswordOnlyWithExplicitUnlockedMarker() {
        val records = records().replace(
            "\"password_source\":\"connection\"",
            "\"has_password\":false,\"password_source\":\"connection\"",
        ).replace(secretForTest("inline-password"), "plain-inline-password")
        val result = NyaBackupDecoder().decode(backup(records), password)
        assertEquals("plain-inline-password", result.passwordsByHostId["inline"])
        val whitespaceRecords = records.replace("plain-inline-password", "   ")
        assertEquals("   ", NyaBackupDecoder().decode(backup(whitespaceRecords), password).passwordsByHostId["inline"])
        val lockedRecords = records.replace("\"has_password\":false", "\"has_password\":true")
        assertEquals(NyaBackupImportError.CREDENTIALS_FAILED, assertThrows(NyaBackupImportException::class.java) {
            NyaBackupDecoder().decode(backup(lockedRecords), password)
        }.reason)
    }

    @Test
    fun failsBeforeInstallationIfVaultKeyOrCredentialCannotBeDecrypted() {
        for (records in listOf(records(includeMasterKey = false), records(corruptSecret = true))) {
            assertEquals(
                NyaBackupImportError.CREDENTIALS_FAILED,
                assertThrows(NyaBackupImportException::class.java) {
                    NyaBackupDecoder().decode(backup(records), password)
                }.reason,
            )
        }
    }

    @Test
    fun rejectsMissingSessionsAndArchiveWithoutSnapshot() {
        for (archive in listOf(backup("{}"), backup(records(), entryName = "other.redb"))) {
            assertEquals(
                NyaBackupImportError.SNAPSHOT_MISSING,
                assertThrows(NyaBackupImportException::class.java) {
                    NyaBackupDecoder().decode(archive, password)
                }.reason,
            )
        }
    }

    @Test
    fun verifiesOptionalLocalGpuiBackupWithoutLoggingUserData() {
        val path = System.getenv("NYATERM_TEST_BACKUP")
        val exportPassword = System.getenv("NYATERM_TEST_PASSWORD")
        assumeTrue(path != null && exportPassword != null)
        val result = NyaBackupDecoder().decode(File(path!!).readBytes(), exportPassword!!)
        assertEquals(203, result.hosts.size)
        assertEquals(19, result.skippedConnections)
        assertEquals(16, result.categories.size)
        assertEquals(4, result.accounts.size)
        assertEquals(6, result.sshKeys.size)
        assertEquals(2, result.otpAccounts.size)
        assertEquals(12, result.passwordsByHostId.size)
        assertTrue(result.accounts.all { it.password != null })
        assertTrue(result.sshKeys.all { it.privateKey.isNotEmpty() })
        assertTrue(result.hosts.none { it.icon == "null" || it.username == "null" })
    }

    // Synthetic verbatim JSON records exercise the existing redb value scanner.
    // Encryption interoperability is covered by independent binary vectors.
    private fun records(includeMasterKey: Boolean = true, corruptSecret: Boolean = false): String {
        val wrappingKey = sha256("nyaterm-key-wrap-v1:$password")
        val token = if (includeMasterKey) Base64.getEncoder().encodeToString(encrypt(masterKey, wrappingKey)) else ""
        fun secret(value: String) = Base64.getEncoder().encodeToString(encrypt(value.toByteArray(), masterKey))
        val accountPassword = if (corruptSecret) "broken-secret" else secret("account-password")
        return """
            "$token"
            {"custom_icons":[],"groups":[{"id":"root","name":"Root","parent_id":null},{"id":"child","name":"Child","parent_id":"root"}],"connections":[
              {"id":"account-host","name":"Account host","type":"ssh","host":"example.test","username":"connection-user","group_id":"child","icon":null,"auth":{"mode":"password","account_id":null,"password_id":"account","password":null,"password_source":"account","username_source":"connection","otp_id":"otp","auto_fill_otp":true}},
              {"id":"inline","name":"Inline host","type":"ssh","host":"example.test","auth":{"mode":"key","key_id":"key","password":"${secret("inline-password")}","password_source":"connection"}},
              {"id":"explicit-account","name":"Explicit account","type":"ssh","host":"example.test","auth":{"account_id":"account","password_source":"account","password":"${secret("stale-password")}"}},
              {"id":"local","name":"Local","type":"local_terminal"}
            ]}
            {"passwords":[{"id":"account","name":"Account","username":"account-user","password":"$accountPassword"}]}
            {"keys":[{"id":"key","name":"Key","key":"${secret("private-key")}","cert":null,"passphrase":"${secret("key-passphrase")}"}]}
            {"entries":[{"id":"otp","otp_type":"totp","issuer":"Test","username":"user","secret":"${secret("JBSWY3DPEHPK3PXP")}","algorithm":"SHA1","digits":6,"period":30,"counter":0}]}
        """.trimIndent()
    }

    private fun backup(records: String, zip: Boolean = true, entryName: String = "snapshot.redb"): ByteArray {
        val payload = if (zip) {
            ByteArrayOutputStream().also { output ->
                ZipOutputStream(output).use {
                    it.putNextEntry(ZipEntry(entryName))
                    it.write(records.toByteArray())
                    it.closeEntry()
                }
            }.toByteArray()
        } else records.toByteArray()
        return encrypt(payload, sha256("nyaterm-cloud-snapshot-v1:$password"))
    }

    private fun sha256(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())

    private fun secretForTest(value: String) =
        Base64.getEncoder().encodeToString(encrypt(value.toByteArray(), masterKey))

    private fun encrypt(plain: ByteArray, key: ByteArray): ByteArray {
        val nonce = ByteArray(12) { 42 } // Deterministic test data only.
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return nonce + cipher.doFinal(plain)
    }
}
