package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandRisk
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import org.junit.Assert.*
import org.junit.Test

class AgentConversationStateTest {
    private val reply = AgentMessage(role = AgentMessageRole.ASSISTANT, text = "Server A diagnosis")

    @Test
    fun switchingRestoresEachSessionsMessagesDraftAndError() {
        var state =
            AgentUiState()
                .selectAgentSession("a", "alice@server-a:22")
                .copy(input = "unfinished A", messages = listOf(reply), errorMessage = "A error")
        state = state.selectAgentSession("b", "bob@server-b:2222")
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.input)
        assertNull(state.errorMessage)
        state = state.copy(input = "unfinished B").selectAgentSession("a")
        assertEquals("unfinished A", state.input)
        assertEquals(listOf(reply), state.messages)
        assertEquals("A error", state.errorMessage)
        assertEquals("unfinished B", state.selectAgentSession("b").input)
    }

    @Test
    fun disconnectAndRemovalNeverSelectAnotherRunningHostOrDiscardWork() {
        val state =
            AgentUiState()
                .selectAgentSession("a", "server-a")
                .copy(input = "draft", messages = listOf(reply))
        val disconnected = state.withAvailableAgentSessions(listOf("b"), mapOf("b" to "server-b"))
        assertEquals("a", disconnected.selectedSessionId)
        assertEquals("draft", disconnected.input)
        assertEquals(listOf(reply), disconnected.messages)
        assertEquals("server-a", disconnected.sessionLabels["a"])
        val restored = disconnected.selectAgentSession("b").selectAgentSession("a")
        assertEquals(state.messages, restored.messages)
        assertEquals(state.input, restored.input)
    }

    @Test
    fun initialSelectionWaitsForRunningSessionAndHappensOnlyOnce() {
        val initial =
            AgentUiState().withAvailableAgentSessions(emptyList(), mapOf("starting" to "server"))
        assertNull(initial.selectedSessionId)
        val selected =
            initial.withAvailableAgentSessions(listOf("a", "b"), mapOf("a" to "server-a"))
        assertEquals("a", selected.selectedSessionId)
        assertEquals(
            "a",
            selected.withAvailableAgentSessions(listOf("b"), emptyMap()).selectedSessionId,
        )
    }

    @Test
    fun thinkingAndExecutingCannotBeRedirectedToAnotherSession() {
        for (activity in AgentActivity.entries) {
            val state =
                AgentUiState()
                    .selectAgentSession("a", "server-a")
                    .copy(activity = activity, messages = listOf(reply))
            assertEquals(state, state.selectAgentSession("b", "server-b"))
            assertEquals(
                "a",
                state.withAvailableAgentSessions(listOf("b"), emptyMap()).selectedSessionId,
            )
        }
    }

    @Test
    fun clearingOneConversationDoesNotClearAnotherOrResurrectOldMessages() {
        var state = AgentUiState().selectAgentSession("a").copy(messages = listOf(reply))
        state = state.selectAgentSession("b").copy(input = "B draft")
        state = state.selectAgentSession("a").clearSelectedAgentConversation()
        assertFalse(state.conversations.containsKey("a"))
        state = state.selectAgentSession("b")
        assertEquals("B draft", state.input)
        assertTrue(state.selectAgentSession("a").messages.isEmpty())
    }

    @Test
    fun newConnectionDoesNotInheritOldPendingCommands() {
        val pending =
            AgentMessage(
                role = AgentMessageRole.ASSISTANT,
                text = "Change server A",
                command =
                    AgentCommandProposal(
                        command = "touch /tmp/a",
                        reason = "test",
                        risk = AgentCommandRisk.MUTATING,
                    ),
            )
        val state =
            AgentUiState()
                .selectAgentSession("old", "same-host")
                .copy(messages = listOf(pending))
                .selectAgentSession("reconnected", "same-host")
        assertTrue(state.messages.isEmpty())
        assertEquals(listOf(pending), state.selectAgentSession("old").messages)
    }

    @Test
    fun returningToSameSessionDoesNotResetDraftOrInFlightReply() {
        val state =
            AgentUiState()
                .selectAgentSession("a")
                .copy(
                    input = "draft",
                    messages = listOf(reply),
                    activity = AgentActivity.THINKING,
                )
        val updated = state.selectAgentSession("a", "new display label")
        assertEquals(state.input, updated.input)
        assertEquals(state.messages, updated.messages)
        assertEquals(state.activity, updated.activity)
        assertEquals("new display label", updated.sessionLabels["a"])
    }

    @Test
    fun pendingApprovalBlocksSendingButStillAllowsApproval() {
        val state =
            AgentUiState(
                messages =
                    listOf(
                        AgentMessage(
                            role = AgentMessageRole.ASSISTANT,
                            text = "",
                            command =
                                AgentCommandProposal(
                                    command = "touch file",
                                    reason = "test",
                                    risk = AgentCommandRisk.MUTATING,
                                ),
                        )
                    )
            )
        assertFalse(state.isBusy)
        assertTrue(state.hasPendingCommand)
        assertFalse(state.canSend)
        assertTrue(state.clearSelectedAgentConversation().canSend)
    }
}
