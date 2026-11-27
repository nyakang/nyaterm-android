package com.nyakang.nyaterm.core.terminal

import org.junit.Assert.*
import org.junit.Test

class CommandSnippetTest {
    @Test fun argumentsCannotInjectShellCommands() {
        assertEquals("ls 'a'\\''; touch /tmp/no'", CommandSnippet.expand("ls {{path}}", mapOf("path" to "a'; touch /tmp/no")))
        assertEquals(listOf("path"), CommandSnippet.parameters("{{path}} {{path}}"))
    }
    @Test fun rejectsUnsafePlaceholderContexts() {
        listOf("echo \"{{x}}\"", "echo '{{x}}'", "echo pre{{x}}", "echo `echo {{x}}`", "cat <<EOF\n{{x}}\nEOF").forEach {
            assertFalse(it, CommandSnippet.validTemplate(it))
        }
        assertTrue(CommandSnippet.validTemplate("grep {{pattern}} {{file}} | head -n 10"))
    }
    @Test fun missingOrControlParametersFail() {
        assertTrue(runCatching { CommandSnippet.expand("{{x}}", emptyMap()) }.isFailure)
        assertTrue(runCatching { CommandSnippet.expand("{{x}}", mapOf("x" to "\u0000")) }.isFailure)
    }
}
