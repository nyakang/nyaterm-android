package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.host.HostProfile
import org.junit.Assert.*
import org.junit.Test

class HostMutationsTest {
    private val host = HostProfile("h", "Host", "example.org")

    @Test
    fun favoriteEditPreservesConcurrentIconAndConnectionTime() {
        val latest = host.copy(icon = "linux", lastConnectedAt = 123)
        val result = mergeHostEdit(host, host.copy(favorite = true), latest)
        assertTrue(result.favorite)
        assertEquals("linux", result.icon)
        assertEquals(123L, result.lastConnectedAt)
    }

    @Test
    fun deletingOneHostPreservesQueuedAdditionsAndEdits() {
        val other = host.copy(id = "other")
        val added = host.copy(id = "added")
        val result =
            mergeHostListEdit(
                listOf(host, other),
                listOf(other),
                listOf(host, other.copy(favorite = true), added),
            )
        assertEquals(listOf(other.copy(favorite = true), added), result)
    }

    @Test
    fun deletingReferencedJumpHostIsRejectedWithoutChangingRoute() {
        val target = host.copy(id = "target", jumpHostId = host.id)
        assertThrows(IllegalArgumentException::class.java) { requireValidJumpHosts(listOf(target)) }
        requireValidJumpHosts(listOf(host, target))
        requireValidJumpHosts(emptyList())
    }
}
