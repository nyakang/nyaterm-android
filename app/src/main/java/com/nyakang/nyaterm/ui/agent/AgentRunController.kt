package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.diagnostics.*

import com.nyakang.nyaterm.core.agent.AgentCommandClassifier
import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentProviderSettings
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Owns the conversation execution state machine independently of settings and storage. */
internal class AgentRunController(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val _state: MutableStateFlow<AgentUiState>,
    private val client: com.nyakang.nyaterm.core.agent.AgentCompletionClient,
    private val readApiKey: (AgentProviderSettings) -> String?,
    private val userFacingError: (Throwable) -> String,
) {
    private var activeJob: Job? = null

    fun send(
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) {
        val current = _state.value
        if (!current.canSend) return
        val prompt = current.input.trim()
        if (prompt.isBlank()) return
        val sessionId = current.selectedSessionId
        if (sessionId == null) {
            _state.update { it.copy(errorMessage = "Select a running terminal session first") }
            return
        }
        if (current.provider.model.isBlank()) {
            _state.update { it.copy(errorMessage = "Configure an AI model first") }
            return
        }

        val userMessage =
            AgentMessage(
                role = AgentMessageRole.USER,
                text = prompt,
            )
        _state.update {
            it.copy(
                input = "",
                messages = it.messages + userMessage,
                activity = AgentActivity.THINKING,
                errorMessage = null,
            )
        }
        launchAgentLoop(sessionId, readTerminal, executeCommand)
    }

    fun approveCommand(
        proposalId: String,
        executeCommand: suspend (String, String) -> String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) {
        val current = _state.value
        if (current.isBusy) return
        val sessionId = current.selectedSessionId ?: return
        val proposal =
            current.messages.asSequence().mapNotNull(AgentMessage::command).firstOrNull {
                it.id == proposalId && it.status == AgentCommandStatus.PENDING
            } ?: return

        _state.update { it.copy(activity = AgentActivity.EXECUTING) }
        activeJob = scope.launch {
            try {
                executeProposal(sessionId, proposal, executeCommand)
                runAgentLoop(sessionId, readTerminal, executeCommand)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (error !is com.nyakang.nyaterm.core.agent.AgentHttpException && error !is java.io.IOException)
                    Diagnostics.record(DiagnosticEvent.AGENT_FAILED, error = error)
                val message = userFacingError(error)
                _state.update {
                    it.copy(
                        activity = null,
                        errorMessage = message,
                    )
                }
            }
        }
    }

    fun rejectCommand(
        proposalId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) {
        if (_state.value.isBusy) return
        val current = _state.value
        val sessionId = current.selectedSessionId ?: return
        val proposal =
            current.messages.asSequence().mapNotNull(AgentMessage::command).firstOrNull {
                it.id == proposalId && it.status == AgentCommandStatus.PENDING
            } ?: return
        updateCommand(proposalId) { it.copy(status = AgentCommandStatus.REJECTED) }
        appendToolMessage(
            text =
                if (proposal.toolCallId != null) {
                    "The user rejected this terminal command. Choose a different approach if one is available."
                } else {
                    "User rejected command: ${proposal.command}\n" +
                        "Choose a different approach if one is available."
                },
            toolCallId = proposal.toolCallId,
        )
        launchAgentLoop(sessionId, readTerminal, executeCommand)
    }

    fun cancelThinking() {
        if (_state.value.activity != AgentActivity.THINKING) return
        activeJob?.cancel()
        activeJob = null
        // Remove the unfinished reply before allowing a session switch; cancellation
        // cleanup may run after the old conversation has already been archived.
        _state.update {
            it.copy(activity = null, messages = it.messages.filterNot(AgentMessage::isStreaming))
        }
    }

    private fun launchAgentLoop(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) {
        activeJob?.cancel()
        _state.update { it.copy(activity = AgentActivity.THINKING) }
        activeJob = scope.launch {
            try {
                runAgentLoop(sessionId, readTerminal, executeCommand)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (error !is com.nyakang.nyaterm.core.agent.AgentHttpException && error !is java.io.IOException)
                    Diagnostics.record(DiagnosticEvent.AGENT_FAILED, error = error)
                val message = userFacingError(error)
                _state.update {
                    it.copy(
                        activity = null,
                        errorMessage = message,
                    )
                }
            }
        }
    }

    private suspend fun runAgentLoop(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) {
        var autoExecutedSteps = 0
        while (true) {
            _state.update {
                it.copy(
                    activity = AgentActivity.THINKING,
                    errorMessage = null,
                )
            }
            val proposal = requestNextStep(sessionId, readTerminal)
            if (proposal == null) {
                _state.update { it.copy(activity = null) }
                return
            }
            val settings = _state.value.provider
            if (
                !AgentCommandClassifier.canAutoExecute(
                    proposal.command,
                    settings.commandExecutionPolicy,
                ) || autoExecutedSteps >= settings.maxAutoReadOnlySteps
            ) {
                _state.update { it.copy(activity = null) }
                return
            }

            executeProposal(sessionId, proposal, executeCommand)
            autoExecutedSteps++
        }
    }

    private suspend fun requestNextStep(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ): AgentCommandProposal? {
        val terminal =
            readTerminal(sessionId)
                ?: throw IllegalStateException("Terminal session is unavailable")
        val snapshot = _state.value
        val settings = snapshot.provider
        val history = snapshot.messages.filterNot(AgentMessage::isStreaming)
        val streamingMessage =
            AgentMessage(
                role = AgentMessageRole.ASSISTANT,
                text = "",
                isStreaming = true,
            )
        _state.update {
            it.copy(messages = it.messages + streamingMessage)
        }

        return try {
            val reply =
                client.complete(
                    settings = settings,
                    apiKey = readApiKey(settings),
                    messages = history,
                    terminal = terminal,
                    onPartialReply = { partial ->
                        updateMessage(streamingMessage.id) { message ->
                            message.copy(text = partial, isStreaming = true)
                        }
                    },
                )
            val proposal =
                reply.command?.let { command ->
                    AgentCommandProposal(
                        command = command,
                        reason = reply.commandReason.orEmpty().ifBlank { reply.reply },
                        risk = AgentCommandClassifier.classify(command),
                        toolCallId = reply.toolCallId,
                        toolName = reply.toolName,
                    )
                }
            updateMessage(streamingMessage.id) { message ->
                message.copy(
                    text = reply.reply,
                    command = proposal,
                    isStreaming = false,
                )
            }
            proposal
        } catch (error: Throwable) {
            _state.update { state ->
                state.copy(messages = state.messages.filterNot { it.id == streamingMessage.id })
            }
            throw error
        }
    }

    private suspend fun executeProposal(
        sessionId: String,
        proposal: AgentCommandProposal,
        executeCommand: suspend (String, String) -> String,
    ) {
        updateCommand(proposal.id) {
            it.copy(status = AgentCommandStatus.RUNNING, output = null)
        }
        _state.update {
            it.copy(activity = AgentActivity.EXECUTING, errorMessage = null)
        }

        try {
            val output = executeCommand(sessionId, proposal.command)
            val truncatedOutput = output.takeLast(MAX_TOOL_OUTPUT_CHARS)
            updateCommand(proposal.id) {
                it.copy(
                    status = AgentCommandStatus.COMPLETED,
                    output = truncatedOutput,
                )
            }
            appendToolMessage(
                text =
                    if (proposal.toolCallId != null) {
                        truncatedOutput.ifBlank { "(command completed with no terminal output)" }
                    } else {
                        buildString {
                            append("Executed command: ")
                            append(proposal.command)
                            append("\nTerminal result:\n")
                            append(truncatedOutput.ifBlank { "(no output)" })
                        }
                    },
                toolCallId = proposal.toolCallId,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val message = userFacingError(error)
            updateCommand(proposal.id) {
                it.copy(
                    status = AgentCommandStatus.FAILED,
                    output = message,
                )
            }
            appendToolMessage(text = message, toolCallId = proposal.toolCallId)
            throw error
        }
    }

    private fun appendToolMessage(
        text: String,
        toolCallId: String? = null,
    ) {
        _state.update {
            it.copy(
                messages =
                    it.messages +
                        AgentMessage(
                            role = AgentMessageRole.TOOL,
                            text = text,
                            toolCallId = toolCallId,
                        )
            )
        }
    }

    private fun updateMessage(
        messageId: String,
        transform: (AgentMessage) -> AgentMessage,
    ) {
        _state.update { state ->
            state.copy(
                messages =
                    state.messages.map { message ->
                        if (message.id == messageId) transform(message) else message
                    }
            )
        }
    }

    private fun updateCommand(
        proposalId: String,
        transform: (AgentCommandProposal) -> AgentCommandProposal,
    ) {
        _state.update { state ->
            state.copy(
                messages =
                    state.messages.map { message ->
                        val command = message.command
                        if (command?.id == proposalId) {
                            message.copy(command = transform(command))
                        } else {
                            message
                        }
                    }
            )
        }
    }

    private companion object {
        const val MAX_TOOL_OUTPUT_CHARS = 16 * 1024
    }
}
