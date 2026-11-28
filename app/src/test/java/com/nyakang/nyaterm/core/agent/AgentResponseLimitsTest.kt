package com.nyakang.nyaterm.core.agent

import java.io.StringReader
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AgentResponseLimitsTest {
    private fun stream(parts: List<String>): java.io.BufferedReader = StringReader(parts.joinToString("") {
        "data: " + JSONObject().put("choices", JSONArray().put(JSONObject().put("delta",
            JSONObject().put("content", it)))) + "\n"
    } + "data: [DONE]\n").buffered()

    @Test fun legacyReplyDecodesEverySplitIncludingEscapesAndIgnoresNestedFields() {
        val json = """{"command":{"reason":"fake \"reply\": value","reply":"nested"},"reply":"中文\n\uD83D\uDE00\\\"tail"}"""
        val expected = JSONObject(json).getString("reply")
        for (size in 1..json.length) {
            val field = IncrementalReplyField()
            json.chunked(size).forEach(field::append)
            assertEquals(expected, field.text())
        }
    }

    @Test fun throttlingAvoidsSnapshotWorkAndAlwaysEmitsFinalText() {
        var now = 0L
        var copies = 0
        val emissions = mutableListOf<String>()
        val emitter = AgentPartialEmitter(emissions::add) { now }
        emitter.update { copies++; "a" }
        repeat(100) { emitter.update { copies++; "ab" } }
        assertEquals(1, copies)
        now = STREAM_UI_INTERVAL_NANOS
        emitter.update { copies++; "ab" }
        emitter.finish("abc")
        assertEquals(listOf("a", "ab", "abc"), emissions)
        assertEquals(2, copies)
    }

    @Test fun codecsPublishCompleteReplyWithFrozenClock() {
        val emitted = mutableListOf<String>()
        val reply = AgentNativeCodec.readNativeStreaming(stream(listOf("a", "b", "c")), emitted::add) { 0L }
        assertEquals("abc", reply.reply)
        assertEquals(listOf("a", "abc"), emitted)
        emitted.clear()
        val raw = """{"reply":"中文\nend","command":null}"""
        assertEquals(raw, AgentLegacyCodec.readLegacyStreamingContent(stream(raw.map(Char::toString)), emitted::add) { 0L })
        assertEquals("中文\nend", emitted.last())
    }

    @Test fun limitsAreEnforcedBeforeAppendingAndBeforeReadingWholeLine() {
        val accumulator = StringBuilder("ab")
        assertThrows(AgentResponseTooLargeException::class.java) { AgentResponseLimits.append(accumulator, "cd", 3) }
        assertEquals("ab", accumulator.toString())
        assertThrows(AgentResponseTooLargeException::class.java) {
            StringReader("x".repeat(AgentResponseLimits.LINE_CHARS + 1)).buffered().limitedLines().toList()
        }
        assertEquals(listOf("a", "b", "c"), StringReader("a\r\nb\rc").buffered().limitedLines().toList())
    }

    @Test fun nativeAndLegacyRejectOversizedAccumulatedContent() {
        val pieces = List(6) { "x".repeat(100_000) }
        assertThrows(AgentResponseTooLargeException::class.java) {
            AgentNativeCodec.readNativeStreaming(stream(pieces), {})
        }
        assertThrows(AgentResponseTooLargeException::class.java) {
            AgentLegacyCodec.readLegacyStreamingContent(stream(listOf("{\"reply\":\"") + pieces), {})
        }
        assertThrows(AgentResponseTooLargeException::class.java) {
            AgentNativeCodec.buildNativeReply("", mapOf(0 to NativeToolCallAccumulator("id", "terminal_exec",
                StringBuilder("x".repeat(AgentResponseLimits.ARGUMENT_CHARS + 1)))))
        }
    }
}
