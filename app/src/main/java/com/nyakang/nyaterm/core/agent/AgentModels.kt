package com.nyakang.nyaterm.core.agent

import java.util.UUID

data class AgentProviderSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = "",
    val apiKeySecretId: String? = null,
    val allowInsecureHttp: Boolean = false,
    val protocolPreference: AgentProtocolPreference = AgentProtocolPreference.AUTO,
    val commandExecutionPolicy: AgentCommandExecutionPolicy = AgentCommandExecutionPolicy.BALANCED,
    val maxAutoReadOnlySteps: Int = DEFAULT_MAX_AUTO_READ_ONLY_STEPS,
    val terminalContextChars: Int = DEFAULT_TERMINAL_CONTEXT_CHARS,
    val historyMessageCount: Int = DEFAULT_HISTORY_MESSAGE_COUNT,
) {
    val hasApiKey: Boolean
        get() = apiKeySecretId != null

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MAX_AUTO_READ_ONLY_STEPS = 8
        const val DEFAULT_TERMINAL_CONTEXT_CHARS = 16_000
        const val DEFAULT_HISTORY_MESSAGE_COUNT = 24
    }
}

enum class AgentProtocolPreference {
    AUTO,
    NATIVE_TOOL_CALLING,
    LEGACY_JSON,
}

enum class AgentCommandExecutionPolicy {
    STRICT,
    BALANCED,
    PERMISSIVE,
}

enum class AgentMessageRole {
    USER,
    ASSISTANT,
    TOOL,
}

enum class AgentCommandRisk {
    READ_ONLY,
    MUTATING,
    DANGEROUS,
}

enum class AgentCommandStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    REJECTED,
    FAILED,
}

@kotlinx.serialization.Serializable
data class AgentCommandProposal(
    val id: String = UUID.randomUUID().toString(),
    val command: String,
    val reason: String,
    val risk: AgentCommandRisk,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val status: AgentCommandStatus = AgentCommandStatus.PENDING,
    val output: String? = null,
)

@kotlinx.serialization.Serializable
data class AgentMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AgentMessageRole,
    val text: String,
    val command: AgentCommandProposal? = null,
    val toolCallId: String? = null,
    val isStreaming: Boolean = false,
)

data class AgentTerminalContext(
    val sessionId: String,
    val title: String,
    val destination: String,
    val currentDirectory: String?,
    val transcript: String,
)

enum class AgentModelProtocol {
    NATIVE_TOOL_CALLING,
    LEGACY_JSON,
}

data class AgentModelReply(
    val reply: String,
    val command: String? = null,
    val commandReason: String? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val protocol: AgentModelProtocol,
)
