package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentRunControllerTest {
    private val terminal = AgentTerminalContext("session", "test", "host", null, "")

    @Test
    fun approvalBlocksNewTurnsAndExecutesExactlyOnce() = runTest {
        var requests = 0
        var executions = 0
        val state =
            MutableStateFlow(
                AgentUiState(
                    provider = AgentProviderSettings(model = "test"),
                    selectedSessionId = terminal.sessionId,
                    input = "inspect",
                )
            )
        val client =
            object : AgentCompletionClient {
                override suspend fun complete(
                    settings: AgentProviderSettings,
                    apiKey: String?,
                    messages: List<AgentMessage>,
                    terminal: AgentTerminalContext,
                    onPartialReply: (String) -> Unit,
                ): AgentModelReply {
                    requests++
                    if (requests == 1)
                        return AgentModelReply(
                            "",
                            "touch file",
                            "test",
                            "call",
                            "terminal_exec",
                            AgentModelProtocol.NATIVE_TOOL_CALLING,
                        )
                    assertEquals(AgentMessageRole.TOOL, messages.last().role)
                    assertEquals("call", messages.last().toolCallId)
                    return AgentModelReply(
                        "done",
                        protocol = AgentModelProtocol.NATIVE_TOOL_CALLING,
                    )
                }
            }
        val controller =
            AgentRunController(backgroundScope, state, client, { null }, { it.message.orEmpty() })
        val execute: suspend (String, String) -> String = { id, _ ->
            assertEquals(terminal.sessionId, id)
            executions++
            "done"
        }
        controller.send({ terminal }, execute)
        runCurrent()
        val id = state.value.messages.last().command!!.id
        assertTrue(state.value.hasPendingCommand)
        state.value = state.value.copy(input = "another question")
        controller.send({ terminal }, execute)
        runCurrent()
        assertEquals(1, requests)
        assertEquals("another question", state.value.input)
        controller.approveCommand(id, execute, { terminal })
        controller.approveCommand(id, execute, { terminal })
        runCurrent()
        assertEquals(1, executions)
        assertEquals(2, requests)
        assertFalse(state.value.isBusy)
        assertFalse(state.value.hasPendingCommand)
    }

    @Test
    fun canceledReplyCannotModifyNewlySelectedConversation() = runTest {
        val state =
            MutableStateFlow(
                AgentUiState(
                    provider = AgentProviderSettings(model = "test"),
                    selectedSessionId = terminal.sessionId,
                    input = "inspect",
                )
            )
        val client =
            object : AgentCompletionClient {
                override suspend fun complete(
                    settings: AgentProviderSettings,
                    apiKey: String?,
                    messages: List<AgentMessage>,
                    terminal: AgentTerminalContext,
                    onPartialReply: (String) -> Unit,
                ): AgentModelReply = awaitCancellation()
            }
        val controller =
            AgentRunController(backgroundScope, state, client, { null }, { it.message.orEmpty() })
        controller.send({ terminal }, { _, _ -> error("no command") })
        runCurrent()
        controller.cancelThinking()
        state.value = state.value.selectAgentSession("other").copy(input = "other draft")
        runCurrent()
        assertEquals("other", state.value.selectedSessionId)
        assertEquals("other draft", state.value.input)
        assertTrue(state.value.messages.isEmpty())
        assertFalse(state.value.isBusy)
    }
}
