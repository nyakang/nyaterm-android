package com.nyakang.nyaterm.ui.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AgentHistoryController(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val _state: MutableStateFlow<AgentUiState>,
    store: AgentHistoryStore,
) {
    private var historyWritable = true
    private val historyStore: AgentHistoryStore = store
    private val _historyEnabled = MutableStateFlow(historyStore.enabled)
    val historyEnabled: StateFlow<Boolean> = _historyEnabled.asStateFlow()
    private val _historyError = MutableStateFlow<String?>(null)
    val historyError: StateFlow<String?> = _historyError.asStateFlow()

    @OptIn(FlowPreview::class)
    private fun startHistory() = scope.launch {
        try {
            val archive = withContext(Dispatchers.IO) { historyStore.load() }
            _state.update { current ->
                val combined = archive.conversations + current.conversations
                val selected = current.selectedSessionId ?: archive.selectedId
                val restored = combined[selected]
                current.copy(
                    conversations = combined,
                    sessionLabels = archive.labels + current.sessionLabels,
                    selectedSessionId = selected,
                    input =
                        if (current.selectedSessionId == null) restored?.input.orEmpty()
                        else current.input,
                    messages =
                        if (current.selectedSessionId == null) restored?.messages.orEmpty()
                        else current.messages,
                )
            }
        } catch (e: Exception) {
            historyWritable = false
            _historyError.value = e.message
        }
        _state.debounce(500).collect { current ->
            if (_historyEnabled.value && historyWritable) {
                val conversations =
                    current.selectedSessionId?.let { id ->
                        current.conversations +
                            (id to
                                AgentConversationSnapshot(
                                    input = current.input,
                                    messages = current.messages,
                                ))
                    } ?: current.conversations
                try {
                    withContext(Dispatchers.IO) {
                        historyStore.save(
                            AgentArchive(
                                conversations,
                                current.sessionLabels,
                                current.selectedSessionId,
                            )
                        )
                    }
                } catch (e: Exception) {
                    _historyError.value = e.message
                }
            }
        }
    }

    init {
        startHistory()
    }

    fun setHistoryEnabled(enabled: Boolean) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { historyStore.enabled = enabled }
                _historyEnabled.value = enabled
                historyWritable = true
                // Trigger a snapshot immediately after opting in.
                if (enabled) {
                    val current = _state.value
                    val conversations =
                        current.selectedSessionId?.let { id ->
                            current.conversations +
                                (id to
                                    AgentConversationSnapshot(
                                        input = current.input,
                                        messages = current.messages,
                                    ))
                        } ?: current.conversations
                    withContext(Dispatchers.IO) {
                        historyStore.save(
                            AgentArchive(
                                conversations,
                                current.sessionLabels,
                                current.selectedSessionId,
                            )
                        )
                    }
                }
                _historyError.value = null
            } catch (e: Exception) {
                _historyError.value = e.message
            }
        }
    }
}
