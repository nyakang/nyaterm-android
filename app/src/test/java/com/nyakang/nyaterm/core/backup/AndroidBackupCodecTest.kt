package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.*
import com.nyakang.nyaterm.core.host.HostProfile
import org.junit.Assert.*
import org.junit.Test

class AndroidBackupCodecTest {
    private val host =
        HostProfile(
            "h",
            "Server",
            "example.org",
            username = "alice",
            auth = SshAuthConfig(accountId = "account", passwordSource = PasswordSource.ACCOUNT),
        )
    private val result =
        NyaBackupImportResult(
            listOf(host),
            listOf("work"),
            emptyMap(),
            listOf(NyaImportedAccount("account", "Account", "alice", "secret-value")),
            emptyList(),
            emptyList(),
            0,
        )

    @Test
    fun encryptedRoundTripAndFreshSalt() {
        val plain = AndroidBackupCodec.encode(result)
        val first = NyaBackupEncryption.encrypt(plain, "long test password")
        val second = NyaBackupEncryption.encrypt(plain, "long test password")
        assertFalse(first.contentEquals(second))
        assertFalse(first.toString(Charsets.UTF_8).contains("secret-value"))
        assertEquals(result, NyaBackupDecoder().decode(first, "long test password"))
        assertThrows(NyaBackupImportException::class.java) {
            NyaBackupDecoder().decode(first, "wrong password")
        }
        val damaged = first.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertThrows(NyaBackupImportException::class.java) {
            NyaBackupDecoder().decode(damaged, "long test password")
        }
    }

    @Test
    fun legacyFavoriteAndConnectionTimeDoNotPreventImport() {
        val legacy = AndroidBackupCodec.encode(result).toString(Charsets.UTF_8)
            .replace("\"hostname\":\"example.org\"", "\"hostname\":\"example.org\",\"favorite\":true,\"lastConnectedAt\":123")

        assertEquals(result, AndroidBackupCodec.decode(legacy.toByteArray(Charsets.UTF_8)))
        val exported = AndroidBackupCodec.encode(result).toString(Charsets.UTF_8)
        assertFalse(exported.contains("\"favorite\""))
        assertFalse(exported.contains("\"lastConnectedAt\""))
    }

    @Test
    fun mergeRewritesCredentialIdsWithoutChangingExistingHosts() {
        val merged = prepareBackupImport(result, listOf(host), BackupMergeMode.KEEP_BOTH)
        assertNotEquals(host.id, merged.hosts.single().id)
        assertNotEquals(host.auth.accountId, merged.hosts.single().auth.accountId)
        assertEquals(merged.accounts.single().id, merged.hosts.single().auth.accountId)
        assertTrue(
            prepareBackupImport(result, listOf(host), BackupMergeMode.SKIP_EXISTING).hosts.isEmpty()
        )
        assertEquals(
            1,
            prepareBackupImport(result, listOf(host), BackupMergeMode.REPLACE_ALL).hosts.size,
        )
    }

    @Test
    fun duplicateDetectionUsesResolvedAccountUsername() {
        val imported =
            result.copy(
                hosts = listOf(host.copy(username = "")),
                accounts = listOf(result.accounts.single().copy(username = "bob")),
            )
        val existing = listOf(host.copy(username = ""))
        val accounts = listOf(SavedAccount("account", "Account", "alice"))
        assertEquals(
            1,
            prepareBackupImport(imported, existing, BackupMergeMode.SKIP_EXISTING, accounts)
                .hosts
                .size,
        )
        assertTrue(
            prepareBackupImport(
                    imported,
                    existing,
                    BackupMergeMode.SKIP_EXISTING,
                    listOf(accounts.single().copy(username = "bob")),
                )
                .hosts
                .isEmpty()
        )
    }

    @Test
    fun jumpHostReferencesRemapAndInvalidReferencesAreRejected() {
        val target = host.copy(id = "target", jumpHostId = host.id, tmuxSession = "work_1")
        val source = result.copy(hosts = listOf(host, target))
        val merged = prepareBackupImport(source, emptyList(), BackupMergeMode.KEEP_BOTH)
        assertEquals(merged.hosts.first().id, merged.hosts.last().jumpHostId)
        assertThrows(IllegalArgumentException::class.java) {
            AndroidBackupCodec.decode(
                AndroidBackupCodec.encode(result.copy(accounts = emptyList()))
            )
        }
    }

    @Test
    fun exportRejectsDanglingJumpHostBeforeProducingBackupBytes() {
        val invalid = result.copy(hosts = listOf(host.copy(jumpHostId = "deleted")))
        assertThrows(IllegalArgumentException::class.java) { AndroidBackupCodec.encode(invalid) }
    }
}
