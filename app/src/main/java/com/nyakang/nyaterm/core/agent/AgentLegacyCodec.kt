package com.nyakang.nyaterm.core.agent

import java.io.BufferedReader
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal object AgentLegacyCodec {
    fun buildLegacyMessages(
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): JSONArray =
        JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", legacySystemPrompt(terminal)))
            messages.forEach { message ->
                val role =
                    when (message.role) {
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
                }
                    .take(MAX_MESSAGE_CHARS)
                put(JSONObject().put("role", role).put("content", content))
            }
        }

    fun readLegacyCompleteContent(responseText: String): String =
        try {
            val payload = JSONObject(responseText)
            val choices = payload.getJSONArray("choices")
            require(choices.length() > 0)
            val message = choices.getJSONObject(0).getJSONObject("message")
            val rawContent = message.get("content")
            require(rawContent is String)
            AgentResponseLimits.check(rawContent.length, AgentResponseLimits.CONTENT_CHARS)
            rawContent.trim().also {
                require(it.isNotBlank())
            }
        } catch (error: AgentResponseTooLargeException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }

    fun readLegacyStreamingContent(
        reader: BufferedReader,
        onPartialReply: (String) -> Unit,
        nanoTime: () -> Long = System::nanoTime,
    ): String {
        val content = StringBuilder()
        val emitter = AgentPartialEmitter(onPartialReply, nanoTime)
        val replyField = IncrementalReplyField()

        try {
            reader.use { input ->
                val lines = input.limitedLines()
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isBlank()) continue
                    if (data == "[DONE]") break

                    val payload = JSONObject(data)
                    val choices = payload.optJSONArray("choices") ?: continue
                    if (choices.length() == 0) continue
                    val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                    val value = delta.opt("content")
                    if (value == null || value === JSONObject.NULL) continue
                    require(value is String)
                    if (value.isEmpty()) continue

                    AgentResponseLimits.append(content, value, AgentResponseLimits.CONTENT_CHARS)
                    replyField.append(value)
                    emitter.update(replyField::text)
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: AgentResponseTooLargeException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }

        val result = content.toString().trim()
        if (result.isBlank()) {
            throw AgentProviderProtocolException(
                IllegalStateException("Streaming response did not contain message content")
            )
        }
        emitter.finish(parseLegacyReply(result).reply)
        return result
    }

    fun parseLegacyReply(raw: String): AgentModelReply {
        try {
            AgentResponseLimits.check(raw.length, AgentResponseLimits.CONTENT_CHARS)
            val payload = JSONObject(raw.trim())
            val reply = payload.optString("reply").trim()
            val commandValue = payload.opt("command")
            val commandObject =
                when {
                    commandValue == null || commandValue === JSONObject.NULL -> null
                    commandValue is JSONObject -> commandValue
                    else -> throw AgentModelProtocolException()
                }
            commandObject?.let {
                AgentResponseLimits.check(it.toString().length, AgentResponseLimits.ARGUMENT_CHARS)
            }
            val command = commandObject?.optString("shell")?.trim()?.takeIf(String::isNotEmpty)
            val reason = commandObject?.optString("reason")?.trim()?.takeIf(String::isNotEmpty)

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
                protocol = AgentModelProtocol.LEGACY_JSON,
            )
        } catch (error: AgentModelProtocolException) {
            throw error
        } catch (error: AgentResponseTooLargeException) {
            throw error
        } catch (error: Throwable) {
            throw AgentModelProtocolException(error)
        }
    }
}
