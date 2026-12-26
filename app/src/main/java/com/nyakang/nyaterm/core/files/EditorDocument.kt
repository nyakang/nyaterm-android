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
    data class Decoded(
        val text: String,
        val bom: Boolean,
        val sanitized: Boolean = false,
        val removedControlCount: Int = 0,
    )

    fun decode(bytes: ByteArray): Decoded {
        require(bytes.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        val bom = bytes.size >= 3 && bytes[0] == 0xef.toByte() && bytes[1] == 0xbb.toByte() && bytes[2] == 0xbf.toByte()
        val text = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, if (bom) 3 else 0, bytes.size - if (bom) 3 else 0)).toString()
        require('\u0000' !in text) { "File contains binary data" }
        val cleaned = stripTerminalControls(text)
        return Decoded(cleaned.text, bom, cleaned.changed, cleaned.removed)
    }
    fun encode(text: String, bom: Boolean): ByteArray {
        val encoded = Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
            .encode(java.nio.CharBuffer.wrap(text))
        val bytes = ByteArray(encoded.remaining()).also(encoded::get)
        val result = if (bom) byteArrayOf(0xef.toByte(), 0xbb.toByte(), 0xbf.toByte()) + bytes else bytes
        require(result.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        return result
    }

    private data class CleanedText(val text: String, val changed: Boolean, val removed: Int)

    private fun stripTerminalControls(text: String): CleanedText {
        val output = StringBuilder(text.length)
        var state = State.NORMAL
        var changed = false
        var removed = 0
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when (state) {
                State.NORMAL -> when {
                    char == '\u001b' -> {
                        state = State.ESC
                        changed = true
                        removed++
                    }
                    char == '\u009b' -> {
                        state = State.CSI
                        changed = true
                        removed++
                    }
                    char == '\u0090' || char == '\u009d' ||
                        char == '\u009e' || char == '\u009f' -> {
                        state = State.STRING
                        changed = true
                        removed++
                    }
                    char == '\u009c' -> {
                        changed = true
                        removed++
                    }
                    (char.code < 32 && char !in "\t\r\n\u000c") || char.code == 0x7f -> {
                        changed = true
                        removed++
                    }
                    char.code in 0x80..0x9f -> {
                        changed = true
                        removed++
                    }
                    else -> output.append(char)
                }
                State.ESC -> when (char) {
                    '[' -> state = State.CSI
                    ']', 'P', '^', '_' -> state = State.STRING
                    else -> state = State.NORMAL
                }
                State.CSI -> if (char.code in 0x40..0x7e) state = State.NORMAL
                State.STRING -> when {
                    char == '\u0007' -> state = State.NORMAL
                    char == '\u009c' -> state = State.NORMAL
                    char == '\u001b' -> state = State.STRING_ESC
                    else -> Unit
                }
                State.STRING_ESC -> state = if (char == '\\') State.NORMAL else State.STRING
            }
            index++
        }
        return CleanedText(output.toString(), changed, removed)
    }

    private enum class State { NORMAL, ESC, CSI, STRING, STRING_ESC }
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
    val sanitizedReadOnly: Boolean = false,
)
