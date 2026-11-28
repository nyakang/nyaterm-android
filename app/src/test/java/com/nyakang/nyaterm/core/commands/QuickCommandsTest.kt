package com.nyakang.nyaterm.core.commands

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class QuickCommandsTest {
    private fun command(text: String, mode: String = "append") = QuickCommand.create("Test", text).edit("execution_mode" to JsonPrimitive(mode))
    private fun category(id: String, parent: String? = null) = QuickCommandCategory(buildJsonObject {
        put("id", id); put("name", id); parent?.let { put("parent_id", it) }
    })

    @Test fun desktopVariablesSupportUnicodeDefaultsChoicesAndLiteralValues() {
        val command = command("echo {{名字}} {{env=dev}} {{choice|a,b}} {{名字}}")
        assertEquals(listOf("名字", "env", "choice"), QuickCommandTemplate.variables(command).map { it.name })
        assertEquals("echo C:\\temp dev b C:\\temp", QuickCommandTemplate.expand(command, mapOf("名字" to "C:\\temp", "env" to "dev", "choice" to "b")))
        assertEquals("echo {{env}} dev b {{env}}", QuickCommandTemplate.expand(command, mapOf("名字" to "{{env}}", "env" to "dev", "choice" to "b")))
    }

    @Test fun escapesAndExecutionReturnMatchDesktopWithoutChangingWhitespace() {
        val expanded = QuickCommandTemplate.expand(command("  one\\r\\ntwo\\t\\d\\\\end  "), emptyMap())
        assertEquals("  one\r\ntwo\t\\d\\end  ", expanded)
        assertEquals("one\ntwo", QuickCommandTemplate.payload("one\ntwo", false).toString(Charsets.UTF_8))
        assertEquals("one\ntwo\r", QuickCommandTemplate.payload("one\ntwo", true).toString(Charsets.UTF_8))
        for (end in listOf("\r", "\n", "\r\n")) assertEquals("one$end", QuickCommandTemplate.payload("one$end", true).toString(Charsets.UTF_8))
    }

    @Test fun rawModeBypassesVariablesAndEscapesButDoesNotEnableSegmentedSending() {
        val raw = command("{{name}}\\p\\r ").edit("raw_send" to JsonPrimitive(true))
        assertTrue(QuickCommandTemplate.variables(raw).isEmpty())
        assertEquals(raw.command, QuickCommandTemplate.expand(raw, emptyMap()))
        assertEquals(QuickCommandIssue.SEGMENTED, QuickCommandTemplate.issue(raw.edit("segmented_send" to buildJsonObject { put("version", 99) })))
    }

    @Test fun unsupportedTemplatesCannotBeSent() {
        assertNull(QuickCommandTemplate.issue(command("awk '{if (1) {print 2}}'")))
        assertEquals(QuickCommandIssue.PAUSE, QuickCommandTemplate.issue(command("a\\pb")))
        assertNull(QuickCommandTemplate.issue(command("a\\\\pb")))
        assertNull(QuickCommandTemplate.issue(command("echo {{path=C:\\path}}")))
        assertEquals(QuickCommandIssue.MODE, QuickCommandTemplate.issue(command("pwd", "future")))
        assertEquals(QuickCommandIssue.TEMPLATE, QuickCommandTemplate.issue(command("echo {{unclosed")))
        assertThrows(IllegalArgumentException::class.java) { QuickCommandTemplate.expand(command("a\\pb"), emptyMap()) }
    }

    @Test fun oldAndroidSnippetsKeepQuotingAndMigrateIdempotentlyWithoutFiftyItemLimit() {
        val texts = (1..58).map { "echo $it {{path}}" }
        val first = migrateLegacySnippets(QuickCommandLibrary(), texts)
        assertEquals(58, first.commands.size)
        assertEquals(first, migrateLegacySnippets(first, texts))
        assertEquals("echo 1 'a'\\''b'", QuickCommandTemplate.expand(first.commands.first(), mapOf("path" to "a'b")))
        assertTrue(first.commands.all { it.legacyShellParameters && it.executionMode == "append" })
    }

    @Test fun futureFieldsSurviveEditingAndAndroidRoundTrip() {
        val source = Json.parseToJsonElement("""{"commands":[{"id":"c","label":"C","command":"pwd","future":{"nested":[1,2]},"risk_level":"high"}],"categories":[]}""").jsonObject
        val library = QuickCommandLibrary.fromDesktop(source)
        assertEquals(library, mergeQuickCommands(QuickCommandLibrary(), library, QuickCommandMergeMode.SKIP_EXISTING))
        val edited = library.copy(commands = library.commands.map { it.edit("label" to JsonPrimitive("Edited")) })
        val restored = Json.decodeFromString<QuickCommandLibrary>(Json.encodeToString(edited))
        assertEquals(source["commands"]!!.jsonArray[0].jsonObject["future"], restored.commands.single().fields["future"])
    }

    @Test fun mergeModesAreStableAndRemapCategoryReferences() {
        val command = command("pwd").edit("category_id" to JsonPrimitive("child"))
        val library = QuickCommandLibrary(listOf(command), listOf(category("root"), category("child", "root")))
        assertEquals(library, mergeQuickCommands(library, library, QuickCommandMergeMode.SKIP_EXISTING))
        val updated = library.copy(commands = listOf(command.edit("command" to JsonPrimitive("ls"))))
        assertEquals("ls", mergeQuickCommands(library, updated, QuickCommandMergeMode.OVERWRITE).commands.single().command)
        val both = mergeQuickCommands(library, library, QuickCommandMergeMode.KEEP_BOTH)
        assertEquals(2, both.commands.size)
        assertEquals(4, both.categories.size)
        assertNotEquals("child", both.commands.last().categoryId)
        assertNotEquals("root", both.categories.last().parentId)
        both.validate()
    }

    @Test fun selectingChildrenPreservesAncestorsAndDeletingParentPreservesCommands() {
        val command = command("pwd").edit("category_id" to JsonPrimitive("child"))
        val library = QuickCommandLibrary(listOf(command), listOf(category("root"), category("child", "root"), category("other")))
        val selected = library.selectCategories(setOf("child"))
        assertEquals(listOf("root", "child"), selected.categories.map { it.id })
        assertEquals(listOf(command), library.selectCategories(setOf("root")).commands)
        assertEquals(setOf("root", "child"), library.categorySubtree("root"))
        assertTrue(library.selectCategories(setOf("root"), includeDescendants = false).commands.isEmpty())
        val deleted = library.deleteCategory("root")
        assertNull(deleted.categories.first { it.id == "child" }.parentId)
        assertEquals(command, deleted.commands.single())
        assertNull(deleted.deleteCategory("child").commands.single().categoryId)
    }

    @Test fun malformedReferencesAndCyclesAreRejectedBeforeWriting() {
        assertThrows(IllegalArgumentException::class.java) { QuickCommandLibrary(categories = listOf(category("a", "b"), category("b", "a"))).validate() }
        assertThrows(IllegalArgumentException::class.java) { QuickCommandLibrary(listOf(command("pwd").edit("category_id" to JsonPrimitive("absent")))).validate() }
    }
}
