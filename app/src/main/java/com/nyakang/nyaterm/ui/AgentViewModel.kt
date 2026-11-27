package com.nyakang.nyaterm.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.agent.AgentCommandClassifier
import com.nyakang.nyaterm.core.agent.AgentCommandExecutionPolicy
import com.nyakang.nyaterm.core.agent.AgentCommandProposal
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentMessageRole
import com.nyakang.nyaterm.core.agent.AgentModelProtocol
import com.nyakang.nyaterm.core.agent.AgentProviderSettings
import com.nyakang.nyaterm.core.agent.AgentProtocolPreference
import com.nyakang.nyaterm.core.agent.AgentSettingsRepository
import com.nyakang.nyaterm.core.agent.AgentTerminalContext
import com.nyakang.nyaterm.core.agent.AgentModelProtocolException
import com.nyakang.nyaterm.core.agent.AgentProviderProtocolException
import com.nyakang.nyaterm.core.agent.OpenAiCompatibleAgentClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AgentActivity {
    THINKING,
    EXECUTING,
}

data class AgentConnectionTestUiState(
    val isTesting: Boolean = false,
    val protocol: AgentModelProtocol? = null,
    val latencyMs: Long? = null,
    val errorMessage: String? = null,
)

data class AgentUiState(
    val provider: AgentProviderSettings = AgentProviderSettings(),
    val selectedSessionId: String? = null,
    val input: String = "",
    val messages: List<AgentMessage> = emptyList(),
    val activity: AgentActivity? = null,
    val errorMessage: String? = null,
    val connectionTest: AgentConnectionTestUiState = AgentConnectionTestUiState(),
    val conversations: Map<String, AgentConversationSnapshot> = emptyMap(),
    val sessionLabels: Map<String, String> = emptyMap(),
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
    private var historyWritable = true
    private val historyStore = AgentHistoryStore(application)
    private val _historyEnabled = MutableStateFlow(historyStore.enabled)
    val historyEnabled: StateFlow<Boolean> = _historyEnabled.asStateFlow()
    private val _historyError = MutableStateFlow<String?>(null)
    val historyError: StateFlow<String?> = _historyError.asStateFlow()

    @OptIn(FlowPreview::class)
    private fun startHistory() = viewModelScope.launch {
        try {
            val archive = withContext(Dispatchers.IO) { historyStore.load() }
            _state.update { current ->
                val combined = archive.conversations + current.conversations
                val selected = current.selectedSessionId ?: archive.selectedId
                val restored = combined[selected]
                current.copy(conversations = combined, sessionLabels = archive.labels + current.sessionLabels,
                    selectedSessionId = selected,
                    input = if (current.selectedSessionId == null) restored?.input.orEmpty() else current.input,
                    messages = if (current.selectedSessionId == null) restored?.messages.orEmpty() else current.messages)
            }
        } catch (e: Exception) { historyWritable = false; _historyError.value = e.message }
        _state.debounce(500).collect { current ->
            if (_historyEnabled.value && historyWritable) {
                val conversations = current.selectedSessionId?.let { id ->
                    current.conversations + (id to AgentConversationSnapshot(input = current.input, messages = current.messages))
                } ?: current.conversations
                try { withContext(Dispatchers.IO) { historyStore.save(AgentArchive(conversations, current.sessionLabels, current.selectedSessionId)) } }
                catch (e: Exception) { _historyError.value = e.message }
            }
        }
    }
    init { startHistory() }

    fun setHistoryEnabled(enabled: Boolean) { viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { historyStore.enabled = enabled }
            _historyEnabled.value = enabled
            historyWritable = true
            // Trigger a snapshot immediately after opting in.
            if (enabled) {
                val current = _state.value
                val conversations = current.selectedSessionId?.let { id -> current.conversations + (id to AgentConversationSnapshot(input = current.input, messages = current.messages)) } ?: current.conversations
                withContext(Dispatchers.IO) { historyStore.save(AgentArchive(conversations, current.sessionLabels, current.selectedSessionId)) }
            }
            _historyError.value = null
        } catch (e: Exception) { _historyError.value = e.message }
    } }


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
    ) {
        runCatching {
            require(baseUrl.isNotBlank()) { "Base URL must not be blank" }
            val saved = settingsRepository.save(
                baseUrl = baseUrl,
                model = model,
                newApiKey = apiKey,
                clearApiKey = clearApiKey,
            )
            _state.update {
                it.copy(
                    provider = saved,
                    errorMessage = null,
                    connectionTest = AgentConnectionTestUiState(),
                )
            }
        }.onFailure { error ->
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
            val saved = settingsRepository.saveAgentPreferences(
                protocolPreference = protocolPreference,
                commandExecutionPolicy = commandExecutionPolicy,
                maxAutoReadOnlySteps = maxAutoReadOnlySteps,
                terminalContextChars = terminalContextChars,
                historyMessageCount = historyMessageCount,
            )
            _state.update {
                val protocolChanged =
                    it.provider.protocolPreference != saved.protocolPreference
                it.copy(
                    provider = saved,
                    errorMessage = null,
                    connectionTest = if (protocolChanged) {
                        AgentConnectionTestUiState()
                    } else {
                        it.connectionTest
                    },
                )
            }
        }.onFailure { error ->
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
    ) {
        val current = _state.value
        if (current.isBusy || current.connectionTest.isTesting) return
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
        val normalizedModel = model.trim()
        if (normalizedModel.isBlank()) {
            _state.update {
                it.copy(
                    connectionTest = AgentConnectionTestUiState(
                        errorMessage = getApplication<Application>()
                            .getString(R.string.agent_test_model_required),
                    ),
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
                val settings = latestProvider.copy(
                    baseUrl = normalizedBaseUrl,
                    model = normalizedModel,
                )
                val testApiKey = apiKey
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                    ?: if (clearApiKey) {
                        null
                    } else {
                        settingsRepository.readApiKey(latestProvider)
                    }
                val reply = client.complete(
                    settings = settings,
                    apiKey = testApiKey,
                    messages = listOf(
                        AgentMessage(
                            role = AgentMessageRole.USER,
                            text = "Reply with OK. Do not call terminal tools.",
                        ),
                    ),
                    terminal = AgentTerminalContext(
                        sessionId = "settings-test",
                        title = "Agent settings test",
                        destination = "not connected",
                        currentDirectory = null,
                        transcript = "",
                    ),
                )
                _state.update {
                    it.copy(
                        connectionTest = AgentConnectionTestUiState(
                            protocol = reply.protocol,
                            latencyMs = SystemClock.elapsedRealtime() - startedAt,
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        connectionTest = AgentConnectionTestUiState(
                            errorMessage = userFacingError(error),
                        ),
                    )
                }
            }
        }
    }

    fun send(
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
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
        val proposal = current.messages
            .asSequence()
            .mapNotNull(AgentMessage::command)
            .firstOrNull { it.id == proposalId && it.status == AgentCommandStatus.PENDING }
            ?: return

        activeJob = viewModelScope.launch {
            try {
                executeProposal(sessionId, proposal, executeCommand)
                runAgentLoop(sessionId, readTerminal, executeCommand)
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
        val proposal = current.messages
            .asSequence()
            .mapNotNull(AgentMessage::command)
            .firstOrNull { it.id == proposalId && it.status == AgentCommandStatus.PENDING }
            ?: return
        updateCommand(proposalId) { it.copy(status = AgentCommandStatus.REJECTED) }
        appendToolMessage(
            text = if (proposal.toolCallId != null) {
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
        _state.update { it.copy(activity = null, messages = it.messages.filterNot(AgentMessage::isStreaming)) }
    }

    private fun launchAgentLoop(
        sessionId: String,
        readTerminal: suspend (String) -> AgentTerminalContext?,
        executeCommand: suspend (String, String) -> String,
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                runAgentLoop(sessionId, readTerminal, executeCommand)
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
                !AgentCommandClassifier.canAutoExecute(proposal.command, settings.commandExecutionPolicy) ||
                autoExecutedSteps >= settings.maxAutoReadOnlySteps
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
        val terminal = readTerminal(sessionId)
            ?: throw IllegalStateException("Terminal session is unavailable")
        val snapshot = _state.value
        val settings = snapshot.provider
        val history = snapshot.messages.filterNot(AgentMessage::isStreaming)
        val streamingMessage = AgentMessage(
            role = AgentMessageRole.ASSISTANT,
            text = "",
            isStreaming = true,
        )
        _state.update {
            it.copy(messages = it.messages + streamingMessage)
        }

        return try {
            val reply = client.complete(
                settings = settings,
                apiKey = settingsRepository.readApiKey(settings),
                messages = history,
                terminal = terminal,
                onPartialReply = { partial ->
                    updateMessage(streamingMessage.id) { message ->
                        message.copy(text = partial, isStreaming = true)
                    }
                },
            )
            val proposal = reply.command?.let { command ->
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
                text = if (proposal.toolCallId != null) {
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
                messages = it.messages + AgentMessage(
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
                messages = state.messages.map { message ->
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
            is com.nyakang.nyaterm.core.terminal.AgentCommandTimeoutException ->
                application.getString(R.string.agent_error_command_timeout)
            is com.nyakang.nyaterm.core.terminal.AgentCommandFailedException ->
                if (error.status < 0) application.getString(R.string.agent_error_command_closed)
                else application.getString(R.string.agent_error_command_failed, error.status, error.output)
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
