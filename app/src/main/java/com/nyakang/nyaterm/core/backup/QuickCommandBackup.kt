package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.commands.QuickCommandLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Match complete entity roots, not nested command text. Reject ambiguous redb copies. */
internal fun extractQuickCommandsEntity(redb: ByteArray): QuickCommandLibrary? {
    val candidates = mutableSetOf<QuickCommandLibrary>()
    for (prefix in listOf("{\"commands\":", "{\"categories\":")) {
        val needle = prefix.toByteArray()
        var from = 0
        while (from < redb.size) {
            val start = redb.indexOf(needle, from)
            if (start < 0) break
            from = start + 1
            val end = findJsonObjectEnd(redb, start)
            if (end <= start) continue
            val value = runCatching {
                Json.parseToJsonElement(String(redb, start, end - start, Charsets.UTF_8)).jsonObject
            }.getOrNull() ?: continue
            if (!value.containsKey("commands") || !value.containsKey("categories")) continue
            val library = try { QuickCommandLibrary.fromDesktop(value) }
            catch (error: Exception) { throw NyaBackupImportException(NyaBackupImportError.INVALID_FILE, error) }
            candidates.add(library)
        }
    }
    if (candidates.size > 1) throw NyaBackupImportException(NyaBackupImportError.AMBIGUOUS_COMMANDS)
    return candidates.singleOrNull()
}

internal fun decodeQuickCommandBackup(encrypted: ByteArray, password: String): QuickCommandLibrary {
    if (encrypted.size > MAX_PAYLOAD_BYTES) throw NyaBackupImportException(NyaBackupImportError.FILE_TOO_LARGE)
    val decrypted = NyaBackupEncryption.decrypt(encrypted, password)
    var redb: ByteArray? = null
    try {
        val commands = if (AndroidBackupCodec.isNative(decrypted)) {
            AndroidBackupCodec.decodeCommands(decrypted)
        } else {
            redb = if (decrypted.isZipPayload()) extractSnapshotRedb(decrypted) else decrypted
            extractQuickCommandsEntity(redb)
        }
        return commands ?: throw NyaBackupImportException(NyaBackupImportError.COMMANDS_MISSING)
    } finally {
        redb?.fill(0)
        decrypted.fill(0)
    }
}
