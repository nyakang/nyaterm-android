package com.nyakang.nyaterm.ui

import com.nyakang.nyaterm.core.agent.AgentMessage

/** In-memory conversations only: terminal output is never written to preferences. */
data class AgentConversationSnapshot(
    val input: String = "",
    val messages: List<AgentMessage> = emptyList(),
    val errorMessage: String? = null,
)

internal fun AgentUiState.selectAgentSession(sessionId: String, label: String? = null): AgentUiState {
    if (isBusy && selectedSessionId != sessionId) return this
    val labels = sessionLabels + (sessionId to (label ?: sessionLabels[sessionId] ?: sessionId))
    if (selectedSessionId == sessionId) return copy(sessionLabels = labels)

    val saved = selectedSessionId?.let { id ->
        conversations + (id to AgentConversationSnapshot(input, messages, errorMessage))
    } ?: conversations
    val restored = saved[sessionId] ?: AgentConversationSnapshot()
    return copy(
        selectedSessionId = sessionId,
        input = restored.input,
        messages = restored.messages,
        errorMessage = restored.errorMessage,
        conversations = saved,
        sessionLabels = labels,
    )
}

internal fun AgentUiState.withAvailableAgentSessions(
    runningSessionIds: List<String>,
    labels: Map<String, String>,
): AgentUiState {
    val updated = copy(sessionLabels = sessionLabels + labels)
    // A lost connection must never silently redirect a conversation to another host.
    if (selectedSessionId != null || isBusy) return updated
    val first = runningSessionIds.firstOrNull() ?: return updated
    return updated.selectAgentSession(first)
}

internal fun AgentUiState.clearSelectedAgentConversation(): AgentUiState {
    if (isBusy) return this
    return copy(
        messages = emptyList(),
        errorMessage = null,
        conversations = selectedSessionId?.let { conversations - it } ?: conversations,
    )
}
