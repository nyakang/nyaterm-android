package com.nyakang.nyaterm.core.agent

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class AgentProviderProtocolException(
    cause: Throwable? = null,
) : IllegalStateException("Provider returned an incompatible Chat Completions response", cause)

internal class AgentModelProtocolException(
    cause: Throwable? = null,
) : IllegalStateException("Model returned an invalid Agent response", cause)

class OpenAiCompatibleAgentClient {
    suspend fun complete(
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): AgentModelReply = withContext(Dispatchers.IO) {
        require(settings.model.isNotBlank()) { "Model is not configured" }
        val endpoint = chatCompletionsEndpoint(settings.baseUrl)

        val requestBody = JSONObject()
            .put("model", settings.model)
            .put("temperature", 0.2)
            .put("messages", buildMessages(messages, terminal))
            .toString()

        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(requestBody)
            }
            val responseCode = connection.responseCode
            val responseText = (if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            })?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (responseCode !in 200..299) {
                val detail = runCatching {
                    JSONObject(responseText)
                        .optJSONObject("error")
                        ?.optString("message")
                        ?.takeIf(String::isNotBlank)
                }.getOrNull()
                throw IllegalStateException(
                    detail ?: "AI request failed with HTTP $responseCode"
                )
            }

            val content = try {
                val payload = JSONObject(responseText)
                val choices = payload.getJSONArray("choices")
                require(choices.length() > 0)
                val firstChoice = choices.getJSONObject(0)
                val message = firstChoice.getJSONObject("message")
                val rawContent = message.get("content")
                require(rawContent is String)
                rawContent.trim().also {
                    require(it.isNotBlank())
                }
            } catch (error: Throwable) {
                throw AgentProviderProtocolException(error)
            }

            try {
                parseReply(content)
            } catch (error: AgentModelProtocolException) {
                throw error
            } catch (error: Throwable) {
                throw AgentModelProtocolException(error)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun buildMessages(
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): JSONArray = JSONArray().apply {
        put(
            JSONObject()
                .put("role", "system")
                .put("content", systemPrompt(terminal))
        )
        messages.takeLast(MAX_HISTORY_MESSAGES).forEach { message ->
            val role = when (message.role) {
                AgentMessageRole.USER -> "user"
                AgentMessageRole.ASSISTANT -> "assistant"
                AgentMessageRole.TOOL -> "user"
            }
            val content = buildString {
                if (message.role == AgentMessageRole.TOOL) {
                    append("[Terminal tool result]\n")
                }
                append(message.text)
                message.command?.let { command ->
                    append("\n[Command proposal: ")
                    append(command.command)
                    append("]")
                }
            }.take(MAX_MESSAGE_CHARS)
            put(JSONObject().put("role", role).put("content", content))
        }
    }

    private fun systemPrompt(terminal: AgentTerminalContext): String = """
        You are NyaTerm Agent, a terminal-aware assistant embedded in an Android SSH client.
        You help the user understand and operate the currently selected interactive terminal.

        Safety and execution contract:
        - You cannot execute commands yourself. You may only propose one shell command at a time.
        - NyaTerm will show every proposed command to the user and only execute it after explicit approval.
        - Prefer inspection/read-only commands before mutating commands.
        - Never hide destructive behavior inside aliases, encoded payloads, shell substitutions, downloaded scripts, or obfuscated commands.
        - If a task can be answered from the terminal context without a command, do so.
        - Keep commands suitable for the user's existing interactive shell and preserve its current state.
        - Do not request secrets, print credentials, or read likely secret files unless the user explicitly asks and it is necessary.

        Response format:
        Return ONLY one valid JSON object with this exact shape:
        {
          "reply": "concise explanation for the user",
          "command": null
        }
        or:
        {
          "reply": "what you want to do next",
          "command": {
            "shell": "single shell command",
            "reason": "why this command is needed"
          }
        }
        Do not wrap JSON in Markdown fences. Do not include additional top-level keys.

        Current terminal:
        session: ${terminal.title}
        destination: ${terminal.destination}
        cwd: ${terminal.currentDirectory ?: "unknown"}

        Recent terminal transcript:
        --- terminal ---
        ${terminal.transcript.takeLast(MAX_TERMINAL_CHARS)}
        --- end terminal ---
    """.trimIndent()

    private fun parseReply(raw: String): AgentModelReply {
        val payload = JSONObject(raw.trim())
        val reply = payload.optString("reply").trim()
        val commandValue = payload.opt("command")
        val commandObject = when {
            commandValue == null || commandValue === JSONObject.NULL -> null
            commandValue is JSONObject -> commandValue
            else -> throw AgentModelProtocolException()
        }
        val command = commandObject?.optString("shell")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
        val reason = commandObject?.optString("reason")
            ?.trim()
            ?.takeIf(String::isNotEmpty)

        require(reply.isNotBlank() || command != null) {
            "AI response did not contain a reply or command"
        }
        if (commandObject != null) {
            require(command != null) {
                "AI command response did not contain shell"
            }
        }
        return AgentModelReply(
            reply = reply,
            command = command,
            commandReason = reason,
        )
    }

    private fun chatCompletionsEndpoint(baseUrl: String): String {
        val normalized = baseUrl.trim().trimEnd('/')
        require(normalized.isNotBlank()) { "Base URL is not configured" }
        val uri = URI(normalized)
        val scheme = uri.scheme?.lowercase()
        require(scheme == "https" || isLocalHttp(uri)) {
            "AI endpoint must use HTTPS (HTTP is allowed only for localhost)"
        }
        return "$normalized/chat/completions"
    }

    private fun isLocalHttp(uri: URI): Boolean {
        if (uri.scheme?.lowercase() != "http") return false
        return uri.host in setOf("localhost", "127.0.0.1", "::1")
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 90_000
        const val MAX_HISTORY_MESSAGES = 24
        const val MAX_MESSAGE_CHARS = 12_000
        const val MAX_TERMINAL_CHARS = 16_000
    }
}
