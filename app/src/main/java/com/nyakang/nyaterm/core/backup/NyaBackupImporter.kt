package com.nyakang.nyaterm.core.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.ByteArrayOutputStream

/** Reads on the IO dispatcher; decoding finishes before any stored data is replaced. */
class NyaBackupImporter(private val context: Context) {
    suspend fun importHosts(uri: Uri, masterPassword: String): NyaBackupImportResult =
        withContext(Dispatchers.IO) {
            val encrypted = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (output.size() + read > MAX_FILE_BYTES) {
                            throw NyaBackupImportException(NyaBackupImportError.FILE_TOO_LARGE)
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toByteArray()
                } ?: throw NyaBackupImportException(NyaBackupImportError.READ_FAILED)
            } catch (error: IOException) {
                throw NyaBackupImportException(NyaBackupImportError.READ_FAILED, error)
            } catch (error: SecurityException) {
                throw NyaBackupImportException(NyaBackupImportError.READ_FAILED, error)
            }
            NyaBackupDecoder().decode(encrypted, masterPassword)
        }

    private companion object {
        const val MAX_FILE_BYTES = 64 * 1024 * 1024
    }
}
