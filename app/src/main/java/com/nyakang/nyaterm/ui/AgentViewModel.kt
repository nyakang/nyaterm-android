package com.nyakang.nyaterm.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandClassifier
import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentProviderSettings
import com.nyakang.nyaterm.core.agent.AgentSettingsRepository
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.agent.AgentModelProtocolException
import com.nyakang.nyaterm.core.agent.AgentProviderProtocolException
import com.nyakang.nyaterm.core.agent.OpenAiCompatibleAgentClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AgentActivity {
    THINKING,
    EXECUTING,
}

data class AgentUiState(
    val provider: AgentProviderSettings = AgentProviderSettings(),
    val selectedSessionId: String? = null,
    val input: String = "",
    val messages: List<AgentMessage> = emptyList(),
    val activity: AgentActivity? = null,
    val errorMessage: String? = null,
) {
    val isBusy: Boolean
        get() = activity != null
}

class AgentViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val settingsRepository = AgentSettingsRepository(application)
    private val client = OpenAiCompatibleAgentClient()
    private val _state = MutableStateFlow(
        AgentUiState(provider = settingsRepository.load())
    )
    private var activeJob: Job? = null

    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    fun setInput(value: String) {
        _state.update { it.copy(input = value) }
    }

    fun selectSession(sessionId: String) {
        _state.update {
            if (it.isBusy || it.selectedSessionId == sessionId) {
                it
            } else {
                it.copy(
                    selectedSessionId = sessionId,
                    input = "",
                    messages = emptyList(),
                    errorMessage = null,
                )
            }
        }
    }

    fun ensureSelectedSession(runningSessionIds: List<String>) {
        _state.update { current ->
            val selected = current.selectedSessionId
            when {
                selected in runningSessionIds -> current
                current.isBusy -> current
                else -> current.copy(
                    selectedSessionId = runningSessionIds.firstOrNull(),
                    input = "",
                    messages = emptyList(),
                    errorMessage = null,
                )
            }
        }
    }

    fun clearConversation() {
        if (_state.value.isBusy) return
        _state.update { it.copy(messages = emptyList(), errorMessage = null) }
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun saveProvider(
        baseUrl: String,
        model: String,
        apiKey: String?,
        clearApiKey: Boolean = false,
    ) {
        runCatching {
            require(baseUrl.isNotBlank()) { "Base URL must not be blank" }
            val saved = settingsRepository.save(
                baseUrl = baseUrl,
                model = model,
                newApiKey = apiKey,
                clearApiKey = clearApiKey,
            )
            _state.update { it.copy(provider = saved, errorMessage = null) }
        }.onFailure { error ->
            _state.update {
                it.copy(errorMessage = error.message ?: error.javaClass.simpleName)
            }
        }
    }

    fun send(
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) {
        val current = _state.value
        if (current.isBusy) return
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

        val userMessage = AgentMessage(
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
        launchCompletion(sessionId, readTerminal)
    }

    fun approveCommand(
        proposalId: String,
        executeCommand: suspend (String, String) -> String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) {
        val current = _state.value
        if (current.isBusy) return
        val sessionId = current.selectedSessionId ?: return
        val proposal = current.messages
            .asSequence()
            .mapNotNull(AgentMessage::command)
            .firstOrNull { it.id == proposalId && it.status == AgentCommandStatus.PENDING }
            ?: return

        updateCommand(proposalId) { it.copy(status = AgentCommandStatus.RUNNING, output = null) }
        _state.update { it.copy(activity = AgentActivity.EXECUTING, errorMessage = null) }

        activeJob = viewModelScope.launch {
            try {
                val output = executeCommand(sessionId, proposal.command)
                updateCommand(proposalId) {
                    it.copy(
                        status = AgentCommandStatus.COMPLETED,
                        output = output.takeLast(MAX_TOOL_OUTPUT_CHARS),
                    )
                }
                val toolMessage = AgentMessage(
                    role = AgentMessageRole.TOOL,
                    text = buildString {
                        append("Executed command: ")
                        append(proposal.command)
                        append("\nTerminal result:\n")
                        append(output.takeLast(MAX_TOOL_OUTPUT_CHARS))
                    },
                )
                _state.update {
                    it.copy(
                        messages = it.messages + toolMessage,
                        activity = AgentActivity.THINKING,
                    )
                }
                appendCompletion(sessionId, readTerminal)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val message = userFacingError(error)
                updateCommand(proposalId) {
                    it.copy(
                        status = AgentCommandStatus.FAILED,
                        output = message,
                    )
                }
                _state.update {
                    it.copy(
                        activity = null,
                        errorMessage = message,
                    )
                }
            } finally {
                if (_state.value.activity == AgentActivity.EXECUTING) {
                    _state.update { it.copy(activity = null) }
                }
            }
        }
    }

    fun rejectCommand(proposalId: String) {
        if (_state.value.isBusy) return
        val proposal = _state.value.messages
            .asSequence()
            .mapNotNull(AgentMessage::command)
            .firstOrNull { it.id == proposalId && it.status == AgentCommandStatus.PENDING }
            ?: return
        updateCommand(proposalId) { it.copy(status = AgentCommandStatus.REJECTED) }
        _state.update {
            it.copy(
                messages = it.messages + AgentMessage(
                    role = AgentMessageRole.TOOL,
                    text = "User rejected command: ${proposal.command}",
                ),
            )
        }
    }

    fun cancelThinking() {
        if (_state.value.activity != AgentActivity.THINKING) return
        activeJob?.cancel()
        activeJob = null
        _state.update { it.copy(activity = null) }
    }

    private fun launchCompletion(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                appendCompletion(sessionId, readTerminal)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val message = userFacingError(error)
                _state.update {
                    it.copy(
                        activity = null,
                        errorMessage = message,
                    )
                }
            } finally {
                if (_state.value.activity == AgentActivity.THINKING) {
                    _state.update { it.copy(activity = null) }
                }
            }
        }
    }

    private suspend fun appendCompletion(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) {
        val terminal = readTerminal(sessionId)
            ?: throw IllegalStateException("Terminal session is unavailable")
        val snapshot = _state.value
        val settings = snapshot.provider
        val reply = client.complete(
            settings = settings,
            apiKey = settingsRepository.readApiKey(settings),
            messages = snapshot.messages,
            terminal = terminal,
        )
        val proposal = reply.command?.let { command ->
            AgentCommandProposal(
                command = command,
                reason = reply.commandReason.orEmpty().ifBlank { reply.reply },
                risk = AgentCommandClassifier.classify(command),
            )
        }
        _state.update {
            it.copy(
                messages = it.messages + AgentMessage(
                    role = AgentMessageRole.ASSISTANT,
                    text = reply.reply,
                    command = proposal,
                ),
                activity = null,
                errorMessage = null,
            )
        }
    }

    private fun updateCommand(
        proposalId: String,
        transform: (AgentCommandProposal) -> AgentCommandProposal,
    ) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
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

    private fun userFacingError(error: Throwable): String {
        val application = getApplication<Application>()
        return when (error) {
            is AgentProviderProtocolException ->
                application.getString(R.string.agent_error_provider_protocol)
            is AgentModelProtocolException ->
                application.getString(R.string.agent_error_model_protocol)
            else -> error.message ?: error.javaClass.simpleName
        }
    }

    private companion object {
        const val MAX_TOOL_OUTPUT_CHARS = 16 * 1024
    }
}
