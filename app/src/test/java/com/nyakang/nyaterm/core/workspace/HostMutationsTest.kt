package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.host.HostProfile
import org.junit.Assert.*
import org.junit.Test

class HostMutationsTest {
    private val host = HostProfile("h", "Host", "example.org")

    @Test
    fun nameEditPreservesConcurrentIcon() {
        val latest = host.copy(icon = "linux")
        val result = mergeHostEdit(host, host.copy(name = "Renamed host"), latest)
        assertEquals("Renamed host", result.name)
        assertEquals("linux", result.icon)
    }

    @Test
    fun deletingOneHostPreservesQueuedAdditionsAndEdits() {
        val other = host.copy(id = "other")
        val added = host.copy(id = "added")
        val result =
            mergeHostListEdit(
                listOf(host, other),
                listOf(other),
                listOf(host, other.copy(name = "Renamed other"), added),
            )
        assertEquals(listOf(other.copy(name = "Renamed other"), added), result)
    }

    @Test
    fun deletingReferencedJumpHostIsRejectedWithoutChangingRoute() {
        val target = host.copy(id = "target", jumpHostId = host.id)
        assertThrows(IllegalArgumentException::class.java) { requireValidJumpHosts(listOf(target)) }
        requireValidJumpHosts(listOf(host, target))
        requireValidJumpHosts(emptyList())
    }
}
