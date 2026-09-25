package com.nyakang.nyaterm.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TerminalLaunchSpecTest {
    @Test
    fun sshNormalizesHostAndUsername() {
        val spec = TerminalLaunchSpec.ssh(
            host = "  example.com  ",
            port = 2222,
            username = "  nya  ",
        )

        assertEquals(ShellKind.SSH, spec.kind)
        assertEquals("example.com", spec.host)
        assertEquals(2222, spec.port)
        assertEquals("nya", spec.username)
        assertEquals("nya@example.com", spec.destination)
        assertEquals("ssh -p 2222 nya@example.com", spec.displayCommand)
    }

    @Test
    fun sshWithoutUsernameUsesBareHost() {
        val spec = TerminalLaunchSpec.ssh(
            host = "server.internal",
            username = "   ",
        )

        assertEquals(null, spec.username)
        assertEquals("server.internal", spec.destination)
        assertEquals("ssh -p 22 server.internal", spec.displayCommand)
    }

    @Test
    fun sshRejectsBlankHost() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalLaunchSpec.ssh(host = " ")
        }
    }

    @Test
    fun sshRejectsInvalidPort() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalLaunchSpec.ssh(host = "example.com", port = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TerminalLaunchSpec.ssh(host = "example.com", port = 65_536)
        }
    }
}
