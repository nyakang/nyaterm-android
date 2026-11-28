package com.nyakang.nyaterm.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalExtraKeyHeightTest {
    @Test fun defaultsAndLegacySettingsMigrate() {
        assertEquals(TerminalExtraKeyHeight.STANDARD, TerminalExtraKeyHeight.resolve(null, false))
        assertEquals(TerminalExtraKeyHeight.COMPACT, TerminalExtraKeyHeight.resolve(null, true))
    }

    @Test fun explicitHeightOverridesLegacyFlagAndRoundTrips() {
        TerminalExtraKeyHeight.entries.forEach { height ->
            assertEquals(height, TerminalExtraKeyHeight.resolve(height.persistedValue, true))
            assertEquals(height, TerminalExtraKeyHeight.resolve(height.persistedValue, false))
        }
    }

    @Test fun unknownHeightFallsBackToStandard() {
        assertEquals(TerminalExtraKeyHeight.STANDARD, TerminalExtraKeyHeight.resolve("future-height", true))
    }
}
