package com.nyakang.nyaterm.core.terminal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ForwardStatus(
    val running: Boolean = false,
    val error: String? = null,
    val busy: Boolean = false,
)

/** Keep stopped and failed rules available for retry until the session ends. */
internal class SessionForwarding(
    private val bind: (PortForward) -> Unit,
    private val unbind: (PortForward) -> Unit,
) {
    private val mutex = Mutex()
    private val states = MutableStateFlow<Map<PortForward, ForwardStatus>>(emptyMap())
    val rules = states.asStateFlow()

    suspend fun start(rule: PortForward) = serialized { startLocked(rule) }

    suspend fun stop(rule: PortForward, forget: Boolean) = serialized { stopLocked(rule, forget) }

    /** Reconcile an edit without interleaving a concurrent Start or Stop on the old listener. */
    suspend fun replace(old: PortForward, replacement: PortForward?) = serialized {
        if (old == replacement) return@serialized
        val previous = states.value[old] ?: return@serialized
        stopLocked(old, forget = true)
        if (replacement != null && replacement !in states.value) {
            if (previous.running || previous.error != null) startLocked(replacement)
            else states.value = states.value + (replacement to ForwardStatus())
        }
    }

    private suspend fun serialized(block: () -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock { block() }
    }

    private fun startLocked(rule: PortForward) = change(rule) { previous ->
        if (!previous.running) {
            require(states.value.none { (other, status) -> status.running && rule.conflicts(other) }) {
                "Port already forwarded"
            }
            bind(rule)
        }
        ForwardStatus(running = true)
    }

    private fun stopLocked(rule: PortForward, forget: Boolean) = change(rule) { previous ->
        if (previous.running) unbind(rule)
        if (forget) null else ForwardStatus()
    }

    private fun change(rule: PortForward, action: (ForwardStatus) -> ForwardStatus?) {
        val before = states.value
        val previous = before[rule] ?: ForwardStatus()
        states.value = before + (rule to previous.copy(busy = true))
        try {
            val result = action(previous)
            states.value = if (result == null) before - rule else before + (rule to result)
        } catch (cancelled: CancellationException) {
            states.value = before
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: error.javaClass.simpleName
            states.value = before + (rule to previous.copy(error = message))
            throw error
        }
    }

    suspend fun clear() = mutex.withLock { states.value = emptyMap() }
}
