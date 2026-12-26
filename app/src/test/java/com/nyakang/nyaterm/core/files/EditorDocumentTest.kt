package com.nyakang.nyaterm.core.files

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class EditorDocumentTest {
    @Test fun utf8BomMixedLineEndingsAndNoFinalNewlineRoundTripExactly() {
        for (text in listOf("中文\r\nsecond\nthird\rfourth", "", "one\r\n")) {
            for (bom in listOf(true, false)) {
                val bytes = EditorTextCodec.encode(text, bom)
                val decoded = EditorTextCodec.decode(bytes)
                assertEquals(text, decoded.text)
                assertEquals(bom, decoded.bom)
                assertArrayEquals(bytes, EditorTextCodec.encode(decoded.text, decoded.bom))
            }
        }
    }
    @Test fun rejectsBinaryMalformedUtf8AndOversizeContent() {
        for (bytes in listOf(byteArrayOf(0), byteArrayOf(0xc3.toByte(), 0x28), ByteArray(EDITOR_MAX_BYTES + 1) { 65 })) {
            assertTrue(runCatching { EditorTextCodec.decode(bytes) }.isFailure)
        }
        assertTrue(runCatching { EditorTextCodec.encode("中".repeat(EDITOR_MAX_BYTES / 3 + 1), false) }.isFailure)
        val sink = EditorByteSink()
        sink.write(ByteArray(EDITOR_MAX_BYTES))
        assertTrue(runCatching { sink.write(1) }.isFailure)
        assertEquals(EDITOR_MAX_BYTES, sink.size())
    }
    @Test fun stripsTerminalSequencesButPreservesTextLayout() {
        val decoded = EditorTextCodec.decode(
            "hello \u001b[31mred\u001b[0m\u001b]8;;https://example.test\u0007link\u001b]8;;\u0007\u000f\r\n".toByteArray()
        )
        assertEquals("hello redlink\r\n", decoded.text)
        assertTrue(decoded.sanitized)
        assertTrue(decoded.removedControlCount >= 3)
    }

    @Test fun stripsC1AnsiControlSequences() {
        val decoded = EditorTextCodec.decode("before\u009b31mred\u009b0mafter".toByteArray())
        assertEquals("beforeredafter", decoded.text)
        assertTrue(decoded.sanitized)
    }
    @Test fun draftSurvivesRestartPreservesIdentityAndDeletesAtomically() {
        val root = Files.createTempDirectory("editor-drafts").toFile()
        try {
            val target = EditorTarget("host1", "server", 22, "user", "/etc/a.yaml")
            val baseline = EditorBaseline("digest", 4, 10, 33188, 1000, 1000)
            val draft = EditorDraft("valid-id", target, "中文\r\n", true, baseline, 2, 3, 4, true)
            EditorDraftStore(root).write(draft)
            val restarted = EditorDraftStore(root)
            assertEquals(listOf(draft), restarted.list())
            root.resolve("orphan.tmp").writeText("incomplete")
            root.resolve("broken.json").writeText("incomplete")
            assertEquals(listOf(draft), restarted.list())
            assertEquals(listOf(EditorDraftSummary(draft.id, target)), restarted.summaries())
            assertEquals(draft, restarted.read(draft.id))
            restarted.write(draft.copy(text = "new"))
            assertEquals("new", restarted.list().single().text)
            assertEquals("new", restarted.read(draft.id)!!.text)
            val renamed = draft.copy(target = target.copy(path = "/etc/b.yaml"))
            restarted.write(renamed)
            assertEquals(listOf(EditorDraftSummary(draft.id, renamed.target)), restarted.summaries())
            assertEquals(restarted.summaries(), EditorDraftStore(root).summaries())
            restarted.delete(draft.id)
            assertTrue(restarted.list().isEmpty())
            assertTrue(restarted.summaries().isEmpty())
            assertNull(restarted.read(draft.id))
            assertTrue(runCatching { restarted.write(draft.copy(id = "../outside")) }.isFailure)
            assertNotEquals(target, target.copy(hostId = "another"))
            assertNotEquals(target, target.copy(username = "root"))
        } finally { root.deleteRecursively() }
    }
}
