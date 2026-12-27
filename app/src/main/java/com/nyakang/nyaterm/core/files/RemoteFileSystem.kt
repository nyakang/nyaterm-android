package com.nyakang.nyaterm.core.files

import java.io.InputStream
import java.io.OutputStream

data class RemotePath(val value: String) {
    init {
        require(value.isNotBlank()) { "Remote path must not be blank" }
    }

    val name: String
        get() = value.trimEnd('/').substringAfterLast('/').ifBlank { "/" }

    fun child(name: String): RemotePath {
        require(name.isNotBlank()) { "Child name must not be blank" }
        val base = value.trimEnd('/').ifBlank { "/" }
        return RemotePath(if (base == "/") "/$name" else "$base/$name")
    }

    fun parentOrNull(): RemotePath? {
        val normalized = value.trimEnd('/').ifBlank { "/" }
        if (normalized == "/") return null
        val parent = normalized.substringBeforeLast('/', missingDelimiterValue = "/").ifBlank { "/" }
        return RemotePath(parent)
    }

    override fun toString(): String = value
}

data class RemoteFileEntry(
    val name: String,
    val path: RemotePath,
    val isDirectory: Boolean,
    val isSymbolicLink: Boolean,
    val sizeBytes: Long,
    val modifiedTimeSeconds: Long,
    val permissions: Int,
    val linkTargetIsDirectory: Boolean? = null,
)

data class RemoteFileAttributes(
    val path: RemotePath,
    val isDirectory: Boolean,
    val isSymbolicLink: Boolean,
    val sizeBytes: Long,
    val modifiedTimeSeconds: Long,
    val permissions: Int,
    val uid: Int,
    val gid: Int,
)

data class RemoteFileCapabilities(
    val detailedMetadata: Boolean = true,
    val edit: Boolean = true,
    val chmod: Boolean = true,
    val resolveLinks: Boolean = true,
)

interface RemoteFileSystem : AutoCloseable {
    val isConnected: Boolean
    val capabilities: RemoteFileCapabilities get() = RemoteFileCapabilities()
    suspend fun home(): RemotePath
    suspend fun list(path: RemotePath): List<RemoteFileEntry>
    suspend fun stat(path: RemotePath): RemoteFileAttributes
    suspend fun resolve(path: RemotePath): RemotePath = path
    suspend fun chmod(path: RemotePath, mode: Int): Unit = throw UnsupportedOperationException()
    suspend fun createFile(path: RemotePath)
    suspend fun createDirectory(path: RemotePath)
    suspend fun rename(from: RemotePath, to: RemotePath)
    suspend fun delete(path: RemotePath)
    suspend fun upload(
        source: InputStream,
        destination: RemotePath,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    )
    suspend fun download(
        source: RemotePath,
        destination: OutputStream,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    )
    suspend fun readEditorSnapshot(path: RemotePath): EditorSnapshot =
        throw UnsupportedOperationException("Editing is unavailable")
    suspend fun saveEditorSnapshot(
        path: RemotePath, bytes: ByteArray, expected: EditorBaseline, allowDirectOverwrite: Boolean = false,
    ): EditorSaveResult = throw UnsupportedOperationException("Editing is unavailable")
    suspend fun refreshConnectionState(): Boolean
}
