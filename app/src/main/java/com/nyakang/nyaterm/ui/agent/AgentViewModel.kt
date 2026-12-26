package com.nyakang.nyaterm.ui.agent

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentModelProtocolException
import com.nyakang.nyaterm.core.agent.AgentProtocolPreference
import com.nyakang.nyaterm.core.agent.AgentProviderProtocolException
import com.nyakang.nyaterm.core.agent.AgentSettingsRepository
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.agent.OpenAiCompatibleAgentClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AgentViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = AgentSettingsRepository(application)
    private val client = OpenAiCompatibleAgentClient()
    private val _state = MutableStateFlow(AgentUiState(provider = settingsRepository.load()))
    private val runner =
        AgentRunController(
            viewModelScope,
            _state,
            client,
            settingsRepository::readApiKey,
            ::userFacingError,
        )
    private val history =
        AgentHistoryController(viewModelScope, _state, AgentHistoryStore(application))
    val historyEnabled = history.historyEnabled
    val historyError = history.historyError

    fun setHistoryEnabled(enabled: Boolean) = history.setHistoryEnabled(enabled)

    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    fun setInput(value: String) {
        _state.update { it.copy(input = value) }
    }

    fun selectSession(sessionId: String, label: String? = null): Boolean {
        _state.update { it.selectAgentSession(sessionId, label) }
        return _state.value.selectedSessionId == sessionId
    }

    fun ensureSelectedSession(runningSessionIds: List<String>, labels: Map<String, String>) {
        _state.update {
            it.withAvailableAgentSessions(runningSessionIds, labels)
        }
    }

    fun clearConversation() {
        _state.update { it.clearSelectedAgentConversation() }
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun saveProvider(
        baseUrl: String,
        model: String,
        apiKey: String?,
        clearApiKey: Boolean = false,
        allowInsecureHttp: Boolean = _state.value.provider.allowInsecureHttp,
    ) {
        runCatching {
            require(baseUrl.isNotBlank()) { "Base URL must not be blank" }
            val saved =
                settingsRepository.save(
                    baseUrl = baseUrl,
                    model = model,
                    newApiKey = apiKey,
                    clearApiKey = clearApiKey,
                    allowInsecureHttp = allowInsecureHttp,
                )
            _state.update {
                it.copy(
                    provider = saved,
                    errorMessage = null,
                    connectionTest = AgentConnectionTestUiState(),
                )
            }
        }
            .onFailure { error ->
                _state.update {
                    it.copy(errorMessage = error.message ?: error.javaClass.simpleName)
                }
            }
    }

    fun saveAgentPreferences(
        protocolPreference: AgentProtocolPreference,
        commandExecutionPolicy: AgentCommandExecutionPolicy,
        maxAutoReadOnlySteps: Int,
        terminalContextChars: Int,
        historyMessageCount: Int,
    ) {
        runCatching {
            val saved =
                settingsRepository.saveAgentPreferences(
                    protocolPreference = protocolPreference,
                    commandExecutionPolicy = commandExecutionPolicy,
                    maxAutoReadOnlySteps = maxAutoReadOnlySteps,
                    terminalContextChars = terminalContextChars,
                    historyMessageCount = historyMessageCount,
                )
            _state.update {
                val protocolChanged = it.provider.protocolPreference != saved.protocolPreference
                it.copy(
                    provider = saved,
                    errorMessage = null,
                    connectionTest =
                        if (protocolChanged) {
                            AgentConnectionTestUiState()
                        } else {
                            it.connectionTest
                        },
                )
            }
        }
            .onFailure { error ->
                _state.update {
                    it.copy(errorMessage = error.message ?: error.javaClass.simpleName)
                }
            }
    }

    fun clearConnectionTest() {
        val current = _state.value.connectionTest
        if (!current.isTesting && current != AgentConnectionTestUiState()) {
            _state.update { it.copy(connectionTest = AgentConnectionTestUiState()) }
        }
    }

    fun testConnection(
        baseUrl: String,
        model: String,
        apiKey: String?,
        clearApiKey: Boolean = false,
        allowInsecureHttp: Boolean = _state.value.provider.allowInsecureHttp,
    ) {
        val current = _state.value
        if (current.isBusy || current.connectionTest.isTesting) return
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
        val normalizedModel = model.trim()
        if (normalizedModel.isBlank()) {
            _state.update {
                it.copy(
                    connectionTest =
                        AgentConnectionTestUiState(
                            errorMessage =
                                getApplication<Application>()
                                    .getString(R.string.agent_test_model_required)
                        )
                )
            }
            return
        }

        _state.update {
            it.copy(connectionTest = AgentConnectionTestUiState(isTesting = true))
        }
        viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                val latestProvider = _state.value.provider
                val settings =
                    latestProvider.copy(
                        baseUrl = normalizedBaseUrl,
                        model = normalizedModel,
                        allowInsecureHttp = allowInsecureHttp,
                    )
                val testApiKey =
                    apiKey?.trim()?.takeIf(String::isNotEmpty)
                        ?: if (clearApiKey) {
                            null
                        } else {
                            settingsRepository.readApiKey(latestProvider)
                        }
                val reply =
                    client.complete(
                        settings = settings,
                        apiKey = testApiKey,
                        messages =
                            listOf(
                                AgentMessage(
                                    role = AgentMessageRole.USER,
                                    text = "Reply with OK. Do not call terminal tools.",
                                )
                            ),
                        terminal =
                            AgentTerminalContext(
                                sessionId = "settings-test",
                                title = "Agent settings test",
                                destination = "not connected",
                                currentDirectory = null,
                                transcript = "",
                            ),
                    )
                _state.update {
                    it.copy(
                        connectionTest =
                            AgentConnectionTestUiState(
                                protocol = reply.protocol,
                                latencyMs = SystemClock.elapsedRealtime() - startedAt,
                            )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        connectionTest =
                            AgentConnectionTestUiState(errorMessage = userFacingError(error))
                    )
                }
            }
        }
    }

    fun send(
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) = runner.send(readTerminal, executeCommand)

    fun approveCommand(
        proposalId: String,
        executeCommand: suspend (String, String) -> String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
    ) = runner.approveCommand(proposalId, executeCommand, readTerminal)

    fun rejectCommand(
        proposalId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) = runner.rejectCommand(proposalId, readTerminal, executeCommand)

    fun cancelThinking() = runner.cancelThinking()

    private fun userFacingError(error: Throwable): String {
        val application = getApplication<Application>()
        return when (error) {
            is com.nyakang.nyaterm.core.agent.AgentResponseTooLargeException ->
                application.getString(R.string.agent_error_response_too_large)
            is com.nyakang.nyaterm.core.terminal.AgentCommandTimeoutException ->
                application.getString(R.string.agent_error_command_timeout)
            is com.nyakang.nyaterm.core.terminal.AgentCommandFailedException ->
                if (error.status < 0) application.getString(R.string.agent_error_command_closed)
                else
                    application.getString(
                        R.string.agent_error_command_failed,
                        error.status,
                        error.output,
                    )
            is AgentProviderProtocolException ->
                application.getString(R.string.agent_error_provider_protocol)
            is AgentModelProtocolException ->
                application.getString(R.string.agent_error_model_protocol)
            else -> error.message ?: error.javaClass.simpleName
        }
    }
}
