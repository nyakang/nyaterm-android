package com.nyakang.nyaterm.core.agent

/** Every native tool call must be immediately followed by its matching response. */
internal fun completeToolHistory(messages: List<AgentMessage>): List<AgentMessage> = buildList {
    messages.forEachIndexed { index, message ->
        add(message)
        val command = message.command ?: return@forEachIndexed
        val id = command.toolCallId ?: return@forEachIndexed
        if (command.toolName != TERMINAL_TOOL_NAME) return@forEachIndexed
        val next = messages.getOrNull(index + 1)
        if (next?.role == AgentMessageRole.TOOL && next.toolCallId == id) return@forEachIndexed
        check(
            command.status != AgentCommandStatus.PENDING &&
                command.status != AgentCommandStatus.RUNNING
        ) {
            "Resolve the pending terminal command before sending another message"
        }
        add(
            AgentMessage(
                role = AgentMessageRole.TOOL,
                toolCallId = id,
                text =
                    command.output
                        ?: when (command.status) {
                            AgentCommandStatus.REJECTED ->
                                "This command was rejected or expired and was not executed."
                            else -> "The command result is unavailable. Do not assume it succeeded."
                        },
            )
        )
    }
}
