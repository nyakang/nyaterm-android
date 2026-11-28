package com.nyakang.nyaterm.ui.terminal

import org.junit.Assert.*
import org.junit.Test

class TerminalPaneLayoutTest {
    @Test fun narrowWindowUsesOnePaneAndTabletUsesTwo() {
        assertEquals(TerminalPaneAxis.SINGLE, terminalPanePlan(400f, 800f, null).axis)
        assertEquals(TerminalPaneAxis.ROW, terminalPanePlan(900f, 800f, null).axis)
    }
    @Test fun separatingHingesAreNeverCovered() {
        val book = terminalPanePlan(720f, 900f, TerminalFold(true, 350f, 370f))
        assertEquals(TerminalPaneAxis.ROW, book.axis)
        assertEquals(350f, book.first)
        assertEquals(20f, book.gap)
        val tabletop = terminalPanePlan(700f, 800f, TerminalFold(false, 390f, 410f))
        assertEquals(TerminalPaneAxis.COLUMN, tabletop.axis)
        val narrow = terminalPanePlan(700f, 800f, TerminalFold(true, 200f, 220f))
        assertEquals(TerminalPaneAxis.SINGLE, narrow.axis)
        assertEquals(220f, narrow.insetStart)
    }
}
