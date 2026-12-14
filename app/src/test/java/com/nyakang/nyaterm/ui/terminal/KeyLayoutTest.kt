package com.nyakang.nyaterm.ui.terminal

import com.nyakang.nyaterm.core.terminal.TerminalKeySequences
import org.junit.Assert.*
import org.junit.Test

class KeyLayoutTest {
    @Test fun layoutAndSequences() {
        assertEquals((5..32).toList(), TERMINAL_TEXT_SIZE_STEPS)
        assertEquals(decodeLayout(DEFAULT_LAYOUT), decodeLayout("bad"))
        assertEquals(listOf("F1", "DEL"), decodeLayout("F1 DEL\nALT").first())
        assertEquals("\u001bOP", TerminalKeySequences.extra("F1", false, false, false, false))
        assertEquals("\u001b[24;5~", TerminalKeySequences.extra("F12", false, true, false, false))
        assertEquals("\u001bOA", TerminalKeySequences.extra("↑", true, false, false, false))
        assertEquals("\u001b[3~", TerminalKeySequences.extra("DEL", false, false, false, false))
    }
}
