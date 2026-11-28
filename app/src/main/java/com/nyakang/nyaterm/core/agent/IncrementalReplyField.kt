package com.nyakang.nyaterm.core.agent

/** Reads only a top-level JSON string field. Full JSON validation remains the codec's job. */
internal class IncrementalReplyField {
    private var depth = 0
    private var expectingKey = false
    private var key = ""
    private var inString = false
    private var readingKey = false
    private var readingReply = false
    private var escaped = false
    private var unicodeDigits = 0
    private var unicodeValue = 0
    private val keyBuffer = StringBuilder()
    private val reply = StringBuilder()

    fun append(value: String) {
        for (char in value) {
            if (!inString) {
                when (char) {
                    '{', '[' -> { depth++; if (depth == 1) expectingKey = true }
                    '}', ']' -> depth--
                    ',' -> if (depth == 1) { expectingKey = true; key = "" }
                    ':' -> if (depth == 1) expectingKey = false
                    '"' -> {
                        inString = true
                        readingKey = depth == 1 && expectingKey
                        readingReply = depth == 1 && !expectingKey && key == "reply"
                        if (readingKey) keyBuffer.setLength(0)
                        if (readingReply) reply.setLength(0)
                    }
                }
                continue
            }
            if (unicodeDigits > 0) {
                unicodeValue = unicodeValue * 16 + (char.digitToIntOrNull(16)
                    ?: throw IllegalArgumentException("Invalid Unicode escape"))
                unicodeDigits--
                if (unicodeDigits == 0) appendDecoded(unicodeValue.toChar())
            } else if (escaped) {
                escaped = false
                when (char) {
                    'u' -> { unicodeDigits = 4; unicodeValue = 0 }
                    '"', '\\', '/' -> appendDecoded(char)
                    'b' -> appendDecoded('\b')
                    'f' -> appendDecoded('\u000c')
                    'n' -> appendDecoded('\n')
                    'r' -> appendDecoded('\r')
                    't' -> appendDecoded('\t')
                    else -> throw IllegalArgumentException("Invalid escape")
                }
            } else when (char) {
                '\\' -> escaped = true
                '"' -> {
                    inString = false
                    if (readingKey) key = keyBuffer.toString()
                }
                else -> appendDecoded(char)
            }
        }
    }

    fun text(): String = reply.toString()

    private fun appendDecoded(char: Char) {
        if (readingKey) keyBuffer.append(char)
        if (readingReply) reply.append(char)
    }
}
