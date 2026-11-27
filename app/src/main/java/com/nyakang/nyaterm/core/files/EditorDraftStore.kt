package com.nyakang.nyaterm.core.files

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.json.Json

/** Caller serializes IO. Never put draft contents or credentials into saved-instance state. */
internal class EditorDraftStore(private val directory: File) {
    private val json = Json { ignoreUnknownKeys = true }
    fun list(): List<EditorDraft> = directory.listFiles().orEmpty()
        .filter { it.extension == "json" && it.length() <= EDITOR_MAX_BYTES * 7L }
        .mapNotNull { runCatching { json.decodeFromString<EditorDraft>(it.readText()) }.getOrNull() }
        .sortedBy { it.target.path }

    fun write(draft: EditorDraft) {
        directory.mkdirs()
        val target = file(draft.id)
        val temporary = File(directory, "${draft.id}.tmp")
        val bytes = json.encodeToString(draft).toByteArray()
        FileOutputStream(temporary).use { it.write(bytes); it.fd.sync() }
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
    fun delete(id: String) {
        val target = file(id)
        check(!target.exists() || target.delete()) { "Could not remove draft" }
    }
    private fun file(id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,80}")))
        return File(directory, "$id.json")
    }
}
