package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.AgentMessage

/** Conversations can optionally be persisted in an encrypted local archive. */
@kotlinx.serialization.Serializable
@kotlinx.serialization.SerialName("com.nyakang.nyaterm.ui.AgentConversationSnapshot")
data class AgentConversationSnapshot(
    val updatedAt: Long = System.currentTimeMillis(),
    val input: String = "",
    val messages: List<AgentMessage> = emptyList(),
    val errorMessage: String? = null,
)

internal fun AgentUiState.selectAgentSession(sessionId: String, label: String? = null): AgentUiState {
    if (isBusy && selectedSessionId != sessionId) return this
    val labels = sessionLabels + (sessionId to (label ?: sessionLabels[sessionId] ?: sessionId))
    if (selectedSessionId == sessionId) return copy(sessionLabels = labels)

    val saved = selectedSessionId?.let { id ->
        conversations + (id to AgentConversationSnapshot(input = input, messages = messages, errorMessage = errorMessage))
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
