package com.nyakang.nyaterm.core.terminal

import com.nyakang.nyaterm.core.host.StartupScript
import org.junit.Assert.*
import org.junit.Test

class StartupForwardTest {
    @Test fun bindsAndStartupDefaults() {
        val v4 = PortForward(false, 8080, "::1", 80)
        val dual = v4.copy(family = BindFamily.DUAL)
        assertTrue(dual.conflicts(v4))
        assertFalse(v4.conflicts(v4.copy(family = BindFamily.IPv6)))
        assertEquals(listOf("127.0.0.1", "::1"), dual.addresses)
        assertTrue(dual.label.endsWith("[::1]:80"))
        assertFalse(StartupScript().enabled)
        assertEquals("a\rb\r", StartupScript(true, "a\r\nb").terminalBytes().decodeToString())
    }
}
