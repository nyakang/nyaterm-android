package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.agent.AgentMessage
import com.nyakang.nyaterm.core.agent.AgentModelProtocol
import com.nyakang.nyaterm.core.agent.AgentProviderSettings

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
    val hasPendingCommand: Boolean
        get() = messages.any { it.command?.status == AgentCommandStatus.PENDING }

    val canSend: Boolean
        get() = !isBusy && !hasPendingCommand

    val isBusy: Boolean
        get() = activity != null
}
