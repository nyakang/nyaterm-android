package com.nyakang.nyaterm.core.terminal

import java.net.URI
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Observes OSC 7 (file://host/path) escape sequences emitted by remote shells.
 *
 * The bytes are only observed; callers should still pass the original payload to the
 * terminal emulator. This keeps cwd discovery independent from rendering.
 */
internal class Osc7CurrentDirectoryParser(
    private val onDirectory: (String) -> Unit,
) {
    private enum class State {
        TEXT,
        ESCAPE,
        OSC,
        OSC_ESCAPE,
    }

    private var state = State.TEXT
    private val payload = ByteArrayOutputStream()
    private var lastDirectory: String? = null

    fun consume(bytes: ByteArray, count: Int = bytes.size) {
        val limit = count.coerceIn(0, bytes.size)
        for (index in 0 until limit) {
            consume(bytes[index].toInt() and 0xff)
        }
    }

    private fun consume(value: Int) {
        when (state) {
            State.TEXT -> {
                if (value == ESC) state = State.ESCAPE
            }

            State.ESCAPE -> {
                if (value == OSC_START) {
                    payload.reset()
                    state = State.OSC
                } else {
                    state = State.TEXT
                }
            }

            State.OSC -> when (value) {
                BEL -> finishOsc()
                ESC -> state = State.OSC_ESCAPE
                else -> append(value)
            }

            State.OSC_ESCAPE -> {
                if (value == ST_TERMINATOR) {
                    finishOsc()
                } else {
                    append(ESC)
                    append(value)
                    state = State.OSC
                }
            }
        }
    }

    private fun append(value: Int) {
        if (payload.size() >= MAX_OSC_PAYLOAD_LENGTH) {
            payload.reset()
            state = State.TEXT
            return
        }
        payload.write(value)
    }

    private fun finishOsc() {
        val directory = runCatching {
            val text = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(payload.toByteArray())).toString()
            parseDirectory(text)
        }.getOrNull()
        payload.reset()
        state = State.TEXT
        if (directory != null && directory != lastDirectory) {
            lastDirectory = directory
            onDirectory(directory)
        }
    }

    private fun parseDirectory(value: String): String? {
        if (!value.startsWith(OSC7_PREFIX)) return null
        val uri = runCatching { URI(value.removePrefix(OSC7_PREFIX)) }.getOrNull() ?: return null
        if (!uri.scheme.equals(FILE_SCHEME, ignoreCase = true)) return null
        return uri.path
            ?.takeIf { it.startsWith('/') }
            ?.takeIf(String::isNotBlank)
            ?.takeIf { path -> path.none { it.code < 0x20 || it.code == 0x7f } }
    }

    private companion object {
        const val ESC = 0x1b
        const val BEL = 0x07
        const val OSC_START = ']'.code
        const val ST_TERMINATOR = '\\'.code
        const val MAX_OSC_PAYLOAD_LENGTH = 8 * 1024
        const val OSC7_PREFIX = "7;"
        const val FILE_SCHEME = "file"
    }
}
