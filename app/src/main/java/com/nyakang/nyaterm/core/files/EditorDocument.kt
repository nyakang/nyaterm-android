package com.nyakang.nyaterm.core.files

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import kotlinx.serialization.Serializable

const val EDITOR_MAX_BYTES = 2 * 1024 * 1024

/** A byte limit enforced while streaming, even if the server reports a stale size. */
class EditorByteSink : ByteArrayOutputStream() {
    override fun write(value: Int) {
        require(count < EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        super.write(value)
    }
    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        require(length <= EDITOR_MAX_BYTES - count) { "File exceeds 2 MiB" }
        super.write(bytes, offset, length)
    }
}

object EditorTextCodec {
    data class Decoded(val text: String, val bom: Boolean)
    fun decode(bytes: ByteArray): Decoded {
        require(bytes.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        val bom = bytes.size >= 3 && bytes[0] == 0xef.toByte() && bytes[1] == 0xbb.toByte() && bytes[2] == 0xbf.toByte()
        val text = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, if (bom) 3 else 0, bytes.size - if (bom) 3 else 0)).toString()
        require(text.none { it == '\u0000' || (it.code < 32 && it !in "\t\r\n\u000c") }) { "Not a UTF-8 text file" }
        return Decoded(text, bom)
    }
    fun encode(text: String, bom: Boolean): ByteArray {
        val encoded = Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
            .encode(java.nio.CharBuffer.wrap(text))
        val bytes = ByteArray(encoded.remaining()).also(encoded::get)
        val result = if (bom) byteArrayOf(0xef.toByte(), 0xbb.toByte(), 0xbf.toByte()) + bytes else bytes
        require(result.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        return result
    }
}

fun editorDigest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { "%02x".format(it) }

@Serializable
data class EditorBaseline(
    val sha256: String,
    val size: Long,
    val modified: Long,
    val permissions: Int,
    val uid: Int,
    val gid: Int,
    val symbolicLink: Boolean = false,
) {
    companion object {
        fun from(bytes: ByteArray, attrs: RemoteFileAttributes) = EditorBaseline(
            editorDigest(bytes), bytes.size.toLong(), attrs.modifiedTimeSeconds,
            attrs.permissions, attrs.uid, attrs.gid, attrs.isSymbolicLink,
        )
    }
}

data class EditorSnapshot(val bytes: ByteArray, val baseline: EditorBaseline)

sealed interface EditorSaveResult {
    data class Saved(val snapshot: EditorSnapshot) : EditorSaveResult
    data class Conflict(val current: EditorSnapshot) : EditorSaveResult
    data object NeedsDirectOverwrite : EditorSaveResult
    data class Failed(val cause: Exception) : EditorSaveResult
    data class Uncertain(val cause: Exception) : EditorSaveResult
}

@Serializable
data class EditorTarget(val hostId: String, val hostname: String, val port: Int, val username: String, val path: String) {
    val label: String get() = "$username@$hostname:$port"
}

@Serializable
data class EditorDraft(
    val id: String,
    val target: EditorTarget,
    val text: String,
    val bom: Boolean,
    val baseline: EditorBaseline,
    val selection: Int = 0,
    val scrollX: Int = 0,
    val scrollY: Int = 0,
    val uncertain: Boolean = false,
)
