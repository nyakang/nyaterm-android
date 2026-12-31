package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.PortForwardProfile
import com.nyakang.nyaterm.core.host.PortForwardFamily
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

    private val rule = PortForwardProfile(listenPort = 8080, targetHost = "localhost", targetPort = 80)

    @Test fun editsPreserveForwardDeltasAndUnrelatedQueuedChanges() {
        var base = host
        for (rules in listOf(listOf(rule), listOf(rule.copy(targetPort = 81)),
            listOf(rule.copy(enabled = false)), emptyList())) {
            val edited = base.copy(portForwards = rules)
            val latest = base.copy(icon = "linux")
            val expected = edited.copy(icon = "linux")
            assertEquals(expected, mergeHostEdit(base, edited, latest))
            assertEquals(listOf(expected), mergeHostListEdit(listOf(base), listOf(edited), listOf(latest)))
            assertEquals(rules, mergeHostEdit(base, base.copy(name = "other"), edited).portForwards)
            base = edited
        }
    }

    @Test fun movingAndDeletingRulesPreservesOtherRulesAndHostOrder() {
        val other = host.copy(id = "other")
        val first = SavedForward(host.id, rule)
        val second = SavedForward(host.id, rule.copy(family = PortForwardFamily.IPV6))
        val hosts = editSavedForward(editSavedForward(listOf(host, other), null, first), null, second)
        val moved = editSavedForward(hosts, first, first.copy(hostId = other.id))
        assertEquals(listOf(host.copy(portForwards = listOf(second.profile)),
            other.copy(portForwards = listOf(rule))), moved)
        assertEquals(host, editSavedForward(moved, second, null).first())
        assertThrows(IllegalStateException::class.java) { editSavedForward(moved, first, null) }
        assertThrows(IllegalArgumentException::class.java) {
            editSavedForward(hosts, first, first.copy(profile = rule.copy(family = PortForwardFamily.DUAL)))
        }
    }
}
