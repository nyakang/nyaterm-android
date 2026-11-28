package com.nyakang.nyaterm.core.backup

/** Decodes the portable SSH entities shared by Tauri and GPUI backups. */
internal class NyaBackupDecoder {
    fun decode(encrypted: ByteArray, masterPassword: String): NyaBackupImportResult {
        if (encrypted.size > MAX_PAYLOAD_BYTES) {
            throw NyaBackupImportException(NyaBackupImportError.FILE_TOO_LARGE)
        }
        val decrypted = NyaBackupEncryption.decrypt(encrypted, masterPassword)
        if (AndroidBackupCodec.isNative(decrypted)) {
            try {
                return AndroidBackupCodec.decode(decrypted)
            } finally {
                decrypted.fill(0)
            }
        }
        var redb: ByteArray? = null
        var masterKey: ByteArray? = null
        try {
            redb = if (decrypted.isZipPayload()) extractSnapshotRedb(decrypted) else decrypted
            val commands = extractQuickCommandsEntity(redb)
            val empty = NyaBackupImportResult(emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), 0, commands)
            masterKey = extractSnapshotMasterKey(redb, masterPassword)
            val sessions =
                extractSessionsEntity(redb)
                    ?: return if (commands != null) empty else throw NyaBackupImportException(NyaBackupImportError.SNAPSHOT_MISSING)
            return try { parseHosts(
                sessions = sessions,
                masterKey = masterKey,
                accounts =
                    extractPasswordsEntity(redb)
                        ?.let { parseSavedAccounts(it, masterKey) }
                        .orEmpty(),
                sshKeys = extractKeysEntity(redb)?.let { parseSshKeys(it, masterKey) }.orEmpty(),
                otpAccounts =
                    extractOtpEntity(redb)?.let { parseOtpAccounts(it, masterKey) }.orEmpty(),
            ).copy(quickCommands = commands) } catch (error: NyaBackupImportException) {
                if (error.reason == NyaBackupImportError.NO_SSH_HOSTS && commands != null) empty else throw error
            }
        } finally {
            masterKey?.fill(0)
            redb?.fill(0)
            decrypted.fill(0)
        }
    }
}
