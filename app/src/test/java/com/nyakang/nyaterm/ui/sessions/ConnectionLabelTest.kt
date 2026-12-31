package com.nyakang.nyaterm.ui.sessions

import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionLabelTest {
    @Test
    fun linkedFileSession_doesNotRepeatAddressOrHost() {
        val address = "dev@server:2222"
        for (name in listOf(null, "server", "dev@server", address, "server · $address")) {
            assertEquals(address, connectionLabel(name, "server", "dev", 2222))
        }
    }

    @Test
    fun alias_isPreservedWhenLabelIsReused() {
        val label = connectionLabel("Work", "server", "dev", 22)
        assertEquals("Work · dev@server:22", label)
        assertEquals(label, connectionLabel(label, "server", "dev", 22))
    }

    @Test
    fun noUsername_omitsAtSign() {
        assertEquals("server:22", connectionLabel(null, "server", null, 22))
    }
}
