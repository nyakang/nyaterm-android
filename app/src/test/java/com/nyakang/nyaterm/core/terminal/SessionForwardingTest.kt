package com.nyakang.nyaterm.core.terminal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionForwardingTest {
    private val rule = PortForward(false, 8080, "localhost", 80)

    @Test fun failedRuleIsRetryableAndStoppedRuleIsRetainedUntilDeleted() = runBlocking {
        var occupied = true
        val listeners = mutableSetOf<PortForward>()
        val session = SessionForwarding(
            bind = { check(!occupied) { "Address in use" }; listeners.add(it) },
            unbind = { listeners.remove(it) },
        )
        assertTrue(runCatching { session.start(rule) }.isFailure)
        assertEquals(ForwardStatus(error = "Address in use"), session.rules.value[rule])
        occupied = false
        session.start(rule)
        assertEquals(ForwardStatus(running = true), session.rules.value[rule])
        session.stop(rule, forget = false)
        assertEquals(ForwardStatus(), session.rules.value[rule])
        assertTrue(listeners.isEmpty())
        session.stop(rule, forget = true)
        assertTrue(session.rules.value.isEmpty())
    }

    @Test fun conflictingFailedRuleCannotUnbindTheActiveRule() = runBlocking {
        val listeners = mutableSetOf<PortForward>()
        val session = SessionForwarding({ listeners.add(it) }, { check(listeners.remove(it)) })
        val dual = rule.copy(family = BindFamily.DUAL)
        session.start(rule)
        assertTrue(runCatching { session.start(dual) }.isFailure)
        session.stop(dual, forget = true)
        assertEquals(setOf(rule), listeners)
        session.clear()
        assertTrue(session.rules.value.isEmpty())
    }

    @Test fun editingRebindsActiveRulesButPreservesAnExplicitStop() = runBlocking {
        val listeners = mutableSetOf<PortForward>()
        val session = SessionForwarding({ listeners.add(it) }, { check(listeners.remove(it)) })
        val changed = rule.copy(targetPort = 81)
        session.start(rule)
        session.replace(rule, changed)
        assertEquals(setOf(changed), listeners)
        session.stop(changed, forget = false)
        session.replace(changed, rule)
        assertTrue(listeners.isEmpty())
        assertEquals(mapOf(rule to ForwardStatus()), session.rules.value)
        session.replace(rule, null)
        assertTrue(session.rules.value.isEmpty())
    }
}
