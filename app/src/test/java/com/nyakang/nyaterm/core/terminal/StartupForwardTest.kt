package com.nyakang.nyaterm.core.terminal

import com.nyakang.nyaterm.core.host.StartupScript
import com.nyakang.nyaterm.core.host.PortForwardFamily
import com.nyakang.nyaterm.core.host.PortForwardProfile
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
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
        assertTrue(StartupScript().onReconnect)
        assertEquals("a\rb\r", StartupScript(true, "a\r\nb").terminalBytes().decodeToString())
    }

    @Test fun savedForwardProfilesRoundTripAndConvertToRuntime() {
        val serializer = ListSerializer(PortForwardProfile.serializer())
        for ((family, expected) in listOf(
            PortForwardFamily.IPV4 to BindFamily.IPv4,
            PortForwardFamily.IPV6 to BindFamily.IPv6,
            PortForwardFamily.DUAL to BindFamily.DUAL,
        )) {
            for (remote in listOf(true, false)) {
                val profile = PortForwardProfile(
                    remote = remote, listenPort = 8080, targetHost = "::1", targetPort = 80, family = family,
                )
                val encoded = Json.encodeToString(serializer, listOf(profile))
                val decoded = Json.decodeFromString(serializer, encoded).single()
                assertEquals(profile, decoded)
                assertEquals(expected, decoded.runtime().family)
                assertEquals(profile, decoded.runtime().profile())
                if (remote && family == PortForwardFamily.DUAL) {
                    assertEquals(listOf("localhost"), decoded.runtime().addresses)
                }
            }
        }
    }
}
