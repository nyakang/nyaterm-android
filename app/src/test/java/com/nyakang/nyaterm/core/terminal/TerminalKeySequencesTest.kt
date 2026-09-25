package com.nyakang.nyaterm.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalKeySequencesTest {
    @Test
    fun ctrlSlashUsesUnitSeparator() {
        assertEquals("\u001f", TerminalKeySequences.applyModifiers("/", ctrl = true, alt = false))
    }

    @Test
    fun ctrlQuestionUsesDelete() {
        assertEquals("\u007f", TerminalKeySequences.applyModifiers("?", ctrl = true, alt = false))
    }

    @Test
    fun ctrlLetterUsesAsciiControlCode() {
        assertEquals("\u0001", TerminalKeySequences.applyModifiers("a", ctrl = true, alt = false))
        assertEquals("\u001a", TerminalKeySequences.applyModifiers("Z", ctrl = true, alt = false))
    }

    @Test
    fun altPrefixesEscapeAndPreservesRemainingText() {
        assertEquals(
            "\u001bxbc",
            TerminalKeySequences.applyModifiers("xbc", ctrl = false, alt = true),
        )
    }

    @Test
    fun ctrlAltCombinesOnFirstCodePoint() {
        assertEquals(
            "\u001b\u0001bc",
            TerminalKeySequences.applyModifiers("abc", ctrl = true, alt = true),
        )
    }

    @Test
    fun cursorUsesApplicationModeWithoutModifiers() {
        assertEquals("\u001b[A", TerminalKeySequences.cursor('A', applicationMode = false))
        assertEquals("\u001bOA", TerminalKeySequences.cursor('A', applicationMode = true))
    }

    @Test
    fun cursorUsesXtermModifierParameters() {
        assertEquals(
            "\u001b[1;5D",
            TerminalKeySequences.cursor('D', applicationMode = true, ctrl = true),
        )
        assertEquals(
            "\u001b[1;3C",
            TerminalKeySequences.cursor('C', applicationMode = false, alt = true),
        )
        assertEquals(
            "\u001b[1;7B",
            TerminalKeySequences.cursor('B', applicationMode = false, ctrl = true, alt = true),
        )
    }

    @Test
    fun homeEndAndPageUseSameModifierParameters() {
        assertEquals("\u001b[H", TerminalKeySequences.homeEnd('H'))
        assertEquals("\u001b[1;5F", TerminalKeySequences.homeEnd('F', ctrl = true))
        assertEquals("\u001b[5~", TerminalKeySequences.page(5))
        assertEquals("\u001b[6;3~", TerminalKeySequences.page(6, alt = true))
        assertEquals("\u001b[5;7~", TerminalKeySequences.page(5, ctrl = true, alt = true))
    }
}
