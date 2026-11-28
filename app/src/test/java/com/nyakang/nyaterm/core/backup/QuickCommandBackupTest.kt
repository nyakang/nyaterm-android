package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.commands.*
import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class QuickCommandBackupTest {
    private val password = "synthetic-test-password"
    private val entity = """{"commands":[{"id":"c","label":"Test","command":"pwd","execution_mode":"append","future":42}],"categories":[]}"""
    private fun result(library: QuickCommandLibrary?) = NyaBackupImportResult(emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), 0, library)

    @Test fun commandOnlySnapshotsDoNotRequireSessionsOrCredentials() {
        val file = NyaBackupEncryption.encrypt(("redb-prefix" + entity).toByteArray(), password)
        val library = decodeQuickCommandBackup(file, password)
        assertEquals(1, library.commands.size)
        assertEquals(library, NyaBackupDecoder().decode(file, password).quickCommands)
        assertEquals(JsonPrimitive(42), library.commands.single().fields["future"])
    }

    @Test fun rejectsAmbiguousDifferentCopiesButAcceptsIdenticalCopies() {
        assertEquals(1, extractQuickCommandsEntity((entity + entity).toByteArray())!!.commands.size)
        val error = assertThrows(NyaBackupImportException::class.java) {
            extractQuickCommandsEntity((entity + entity.replace("pwd", "ls")).toByteArray())
        }
        assertEquals(NyaBackupImportError.AMBIGUOUS_COMMANDS, error.reason)
    }

    @Test fun corruptReferencesFailAndWrongPasswordDoesNotDecode() {
        assertEquals(NyaBackupImportError.INVALID_FILE, assertThrows(NyaBackupImportException::class.java) {
            extractQuickCommandsEntity(entity.replace("\"future\":42", "\"category_id\":\"missing\"").toByteArray())
        }.reason)
        val file = NyaBackupEncryption.encrypt(entity.toByteArray(), password)
        assertEquals(NyaBackupImportError.WRONG_PASSWORD, assertThrows(NyaBackupImportException::class.java) { decodeQuickCommandBackup(file, "wrong") }.reason)
        file[file.lastIndex] = (file.last().toInt() xor 1).toByte()
        assertThrows(NyaBackupImportException::class.java) { decodeQuickCommandBackup(file, password) }
    }

    @Test fun oldBackupAbsenceAndExplicitEmptyLibraryStayDistinct() {
        assertNull(AndroidBackupCodec.decode(AndroidBackupCodec.encode(result(null))).quickCommands)
        assertEquals(QuickCommandLibrary(), AndroidBackupCodec.decode(AndroidBackupCodec.encode(result(QuickCommandLibrary()))).quickCommands)
        assertEquals(NyaBackupImportError.COMMANDS_MISSING, assertThrows(NyaBackupImportException::class.java) {
            decodeQuickCommandBackup(NyaBackupEncryption.encrypt(AndroidBackupCodec.encode(result(null)), password), password)
        }.reason)
    }

    @Test fun commandOnlyAndroidImportDoesNotRequireValidUnrelatedHosts() {
        val library = QuickCommandLibrary.fromDesktop(Json.parseToJsonElement(entity).jsonObject)
        val encoded = AndroidBackupCodec.encode(result(library)).toString(Charsets.UTF_8)
            .replace("\"hosts\":[]", "\"hosts\":[{\"future_protocol\":true}]")
        val encrypted = NyaBackupEncryption.encrypt(encoded.toByteArray(), password)
        assertEquals(library, decodeQuickCommandBackup(encrypted, password))
    }

    @Test fun verifiesLocalSampleCountsAndLosslessEncryptedRoundTripWithoutPrintingContent() {
        val path = System.getenv("NYATERM_TEST_BACKUP")
        val secret = System.getenv("NYATERM_TEST_PASSWORD")
        assumeTrue(path != null && secret != null)
        val library = decodeQuickCommandBackup(File(path!!).readBytes(), secret!!)
        assertEquals(58, library.commands.size)
        assertEquals(13, library.categories.size)
        assertEquals(10, library.commands.count { it.pinned })
        assertEquals(48, library.commands.count { it.executionMode == "append" })
        assertEquals(10, library.commands.count { it.executionMode == "execute" })
        assertEquals(33, library.commands.count { '\n' in it.command || '\r' in it.command })
        assertEquals(2, library.commands.count { QuickCommandTemplate.variables(it).isNotEmpty() })
        assertTrue(library.commands.mapNotNull { QuickCommandTemplate.issue(it) }.groupingBy { it }.eachCount().toString(), library.commands.all { QuickCommandTemplate.issue(it) == null })
        assertEquals(library, mergeQuickCommands(library, library, QuickCommandMergeMode.SKIP_EXISTING))
        val exported = NyaBackupEncryption.encrypt(AndroidBackupCodec.encode(result(library)), password)
        assertEquals(library, decodeQuickCommandBackup(exported, password))
    }
}
