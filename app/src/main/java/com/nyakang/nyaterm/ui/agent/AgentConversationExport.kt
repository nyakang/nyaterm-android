package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.AgentMessage

/** Human-readable export only; contains no executable/importable command state. */
internal fun exportAgentConversation(label: String, messages: List<AgentMessage>): String = buildString {
    append("# NyaTerm conversation\n\n")
    append(label.replace('\n', ' ').replace('\r', ' ')).append("\n\n")
    messages.filterNot { it.isStreaming }.forEach { message ->
        append("## ").append(message.role.name).append("\n\n")
        append(message.text).append("\n\n")
        message.command?.let { command ->
            append("Command (").append(command.status.name).append("):\n\n")
            command.command.lineSequence().forEach { append("    ").append(it).append('\n') }
            append('\n').append(command.reason).append("\n\n")
            command.output?.lineSequence()?.forEach { append("    ").append(it).append('\n') }
            append('\n')
        }
    }
}
