package com.nyakang.nyaterm.core.agent

interface AgentCompletionClient {
    suspend fun complete(
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit = {},
    ): AgentModelReply
}
