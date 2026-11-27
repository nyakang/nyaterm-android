package com.nyakang.nyaterm.core.agent

import org.junit.Assert.*
import org.junit.Test

class AgentToolHistoryTest {
    private fun proposal(status: AgentCommandStatus) =
        AgentMessage(
            role = AgentMessageRole.ASSISTANT,
            text = "",
            command =
                AgentCommandProposal(
                    command = "touch file",
                    reason = "test",
                    risk = AgentCommandRisk.MUTATING,
                    toolCallId = "call",
                    toolName = TERMINAL_TOOL_NAME,
                    status = status,
                ),
        )

    @Test
    fun missingPendingResponseCannotBecomeARequest() {
        assertThrows(IllegalStateException::class.java) {
            completeToolHistory(
                listOf(
                    proposal(AgentCommandStatus.PENDING),
                    AgentMessage(role = AgentMessageRole.USER, text = "continue"),
                )
            )
        }
    }

    @Test
    fun restoredRejectedCommandGetsAnExplicitToolResponse() {
        val result =
            completeToolHistory(
                listOf(
                    proposal(AgentCommandStatus.REJECTED),
                    AgentMessage(role = AgentMessageRole.USER, text = "continue"),
                )
            )
        assertEquals(
            listOf(AgentMessageRole.ASSISTANT, AgentMessageRole.TOOL, AgentMessageRole.USER),
            result.map { it.role },
        )
        assertEquals("call", result[1].toolCallId)
    }

    @Test
    fun existingResultIsNotDuplicated() {
        val result = AgentMessage(role = AgentMessageRole.TOOL, text = "done", toolCallId = "call")
        val history = listOf(proposal(AgentCommandStatus.COMPLETED), result)
        assertEquals(history, completeToolHistory(history))
    }
}
