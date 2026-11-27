package com.nyakang.nyaterm.core.host

import org.junit.Assert.*
import org.junit.Test

class QuickConnectTest {
    @Test fun parsesIpv6AndOptions() {
        val host = QuickConnect.parse("ssh -p 2222 -l alice [2001:db8::1]")
        assertEquals("2001:db8::1", host.hostname)
        assertEquals("alice", host.username)
        assertEquals(2222, host.port)
    }
    @Test fun parsesUsername() { assertEquals("alice", QuickConnect.parse("alice@example.org").username) }
    @Test fun rejectsExecutableOrAmbiguousInput() {
        listOf("", "ssh", "ssh -p 0 host", "ssh -p 65536 host", "ssh -i key host", "ssh host uptime", "ssh host;id", "ssh a@b@host", "ssh -l a b@host", "ssh $(id)").forEach {
            assertTrue(it, runCatching { QuickConnect.parse(it) }.isFailure)
        }
    }
}
