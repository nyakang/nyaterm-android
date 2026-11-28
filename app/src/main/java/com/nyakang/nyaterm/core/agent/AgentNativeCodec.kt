package com.nyakang.nyaterm.core.agent

import java.io.BufferedReader
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal data class NativeToolCallAccumulator(
    var id: String? = null,
    var name: String? = null,
    val arguments: StringBuilder = StringBuilder(),
)

internal object AgentNativeCodec {
    fun readNativeStreaming(
        reader: BufferedReader,
        onPartialReply: (String) -> Unit,
        nanoTime: () -> Long = System::nanoTime,
    ): AgentModelReply {
        val content = StringBuilder()
        val toolCalls = linkedMapOf<Int, NativeToolCallAccumulator>()
        val emitter = AgentPartialEmitter(onPartialReply, nanoTime)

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

                    val contentValue = delta.opt("content")
                    if (contentValue is String && contentValue.isNotEmpty()) {
                        AgentResponseLimits.append(content, contentValue, AgentResponseLimits.CONTENT_CHARS)
                        emitter.update { content.toString() }
                    }

                    val callDeltas = delta.optJSONArray("tool_calls") ?: continue
                    for (index in 0 until callDeltas.length()) {
                        val callDelta = callDeltas.getJSONObject(index)
                        val callIndex = callDelta.optInt("index", index)
                        if (callIndex !in toolCalls && toolCalls.isNotEmpty())
                            throw AgentProviderProtocolException(IllegalStateException("Multiple tool calls are unsupported"))
                        val accumulator =
                            toolCalls.getOrPut(callIndex) {
                                NativeToolCallAccumulator()
                            }
                        callDelta.optString("id").takeIf(String::isNotBlank)?.let {
                            accumulator.id = it
                        }

                        val function = callDelta.optJSONObject("function") ?: continue
                        function.optString("name").takeIf(String::isNotBlank)?.let {
                            accumulator.name = it
                        }
                        val arguments = function.optString("arguments")
                        if (arguments.isNotEmpty()) {
                            AgentResponseLimits.append(accumulator.arguments, arguments, AgentResponseLimits.ARGUMENT_CHARS)
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: AgentResponseTooLargeException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }

        val reply = buildNativeReply(content.toString(), toolCalls)
        emitter.finish(reply.reply)
        return reply
    }

    fun readNativeComplete(responseText: String): AgentModelReply {
        try {
            val payload = JSONObject(responseText)
            val choices = payload.getJSONArray("choices")
            require(choices.length() > 0)
            val message = choices.getJSONObject(0).getJSONObject("message")
            val rawContent = message.opt("content")
            val content =
                if (rawContent == null || rawContent === JSONObject.NULL) {
                    ""
                } else {
                    rawContent as? String
                        ?: throw IllegalStateException("Assistant content is not text")
                }

            val toolCalls = linkedMapOf<Int, NativeToolCallAccumulator>()
            val calls = message.optJSONArray("tool_calls")
            if (calls != null) {
                if (calls.length() > 1)
                    throw AgentProviderProtocolException(IllegalStateException("Multiple tool calls are unsupported"))
                for (index in 0 until calls.length()) {
                    val call = calls.getJSONObject(index)
                    val function = call.getJSONObject("function")
                    toolCalls[index] =
                        NativeToolCallAccumulator(
                            id = call.optString("id").takeIf(String::isNotBlank),
                            name = function.optString("name").takeIf(String::isNotBlank),
                            arguments = StringBuilder(function.optString("arguments")),
                        )
                }
            }
            return buildNativeReply(content, toolCalls)
        } catch (error: AgentProviderProtocolException) {
            throw error
        } catch (error: AgentResponseTooLargeException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }
    }

    fun buildNativeReply(
        content: String,
        toolCalls: Map<Int, NativeToolCallAccumulator>,
    ): AgentModelReply {
        AgentResponseLimits.check(content.length, AgentResponseLimits.CONTENT_CHARS)
        toolCalls.values.forEach {
            AgentResponseLimits.check(it.arguments.length, AgentResponseLimits.ARGUMENT_CHARS)
        }
        if (toolCalls.size > 1) {
            throw AgentProviderProtocolException(
                IllegalStateException(
                    "NyaTerm currently accepts one terminal tool call per model step"
                )
            )
        }

        val call = toolCalls.values.singleOrNull()
        if (call == null) {
            val reply = content.trim()
            if (reply.isBlank()) {
                throw AgentProviderProtocolException(
                    IllegalStateException("Assistant returned neither text nor a tool call")
                )
            }
            return AgentModelReply(
                reply = reply,
                protocol = AgentModelProtocol.NATIVE_TOOL_CALLING,
            )
        }

        val callId =
            call.id?.takeIf(String::isNotBlank)
                ?: throw AgentProviderProtocolException(
                    IllegalStateException("Tool call did not include an id")
                )
        val toolName =
            call.name?.takeIf(String::isNotBlank)
                ?: throw AgentProviderProtocolException(
                    IllegalStateException("Tool call did not include a function name")
                )
        if (toolName != TERMINAL_TOOL_NAME) {
            throw AgentProviderProtocolException(
                IllegalStateException("Unsupported tool call: $toolName")
            )
        }

        val arguments =
            try {
                JSONObject(call.arguments.toString())
            } catch (error: Throwable) {
                throw AgentProviderProtocolException(error)
            }
        val command = arguments.optString("command").trim()
        if (command.isBlank()) {
            throw AgentProviderProtocolException(
                IllegalStateException("terminal_exec command is blank")
            )
        }

        return AgentModelReply(
            reply = content.trim(),
            command = command,
            commandReason = arguments.optString("reason").trim().takeIf(String::isNotBlank),
            toolCallId = callId,
            toolName = toolName,
            protocol = AgentModelProtocol.NATIVE_TOOL_CALLING,
        )
    }

    fun buildNativeMessages(
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): JSONArray =
        JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", nativeSystemPrompt(terminal)))

            completeToolHistory(messages).forEach { message ->
                when (message.role) {
                    AgentMessageRole.USER ->
                        put(
                            JSONObject()
                                .put("role", "user")
                                .put("content", message.text.take(MAX_MESSAGE_CHARS))
                        )

                    AgentMessageRole.ASSISTANT -> {
                        val command = message.command
                        val toolCallId = command?.toolCallId
                        if (
                            command != null &&
                                !toolCallId.isNullOrBlank() &&
                                command.toolName == TERMINAL_TOOL_NAME
                        ) {
                            val arguments =
                                JSONObject()
                                    .put("command", command.command)
                                    .put("reason", command.reason)
                                    .toString()
                            put(
                                JSONObject()
                                    .put("role", "assistant")
                                    .put(
                                        "content",
                                        message.text
                                            .take(MAX_MESSAGE_CHARS)
                                            .takeIf(String::isNotBlank) ?: JSONObject.NULL,
                                    )
                                    .put(
                                        "tool_calls",
                                        JSONArray()
                                            .put(
                                                JSONObject()
                                                    .put("id", toolCallId)
                                                    .put("type", "function")
                                                    .put(
                                                        "function",
                                                        JSONObject()
                                                            .put("name", TERMINAL_TOOL_NAME)
                                                            .put("arguments", arguments),
                                                    )
                                            ),
                                    )
                            )
                        } else {
                            put(
                                JSONObject()
                                    .put("role", "assistant")
                                    .put("content", message.text.take(MAX_MESSAGE_CHARS))
                            )
                        }
                    }

                    AgentMessageRole.TOOL -> {
                        if (!message.toolCallId.isNullOrBlank()) {
                            put(
                                JSONObject()
                                    .put("role", "tool")
                                    .put("tool_call_id", message.toolCallId)
                                    .put("content", message.text.take(MAX_MESSAGE_CHARS))
                            )
                        } else {
                            put(
                                JSONObject()
                                    .put("role", "user")
                                    .put(
                                        "content",
                                        "[Terminal tool result]\n${message.text.take(MAX_MESSAGE_CHARS)}",
                                    )
                            )
                        }
                    }
                }
            }
        }

    fun buildNativeTools(strict: Boolean): JSONArray {
        val parameters =
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "command",
                            JSONObject()
                                .put("type", "string")
                                .put(
                                    "description",
                                    "Exactly one non-interactive shell command to run through an independent SSH exec channel.",
                                ),
                        )
                        .put(
                            "reason",
                            JSONObject()
                                .put("type", "string")
                                .put(
                                    "description",
                                    "A short user-facing explanation of why this command is the next required step.",
                                ),
                        ),
                )
                .put("required", JSONArray().put("command").put("reason"))
                .put("additionalProperties", false)

        val function =
            JSONObject()
                .put("name", TERMINAL_TOOL_NAME)
                .put(
                    "description",
                    "Inspect or operate the currently selected terminal. NyaTerm applies its own local risk policy and may require user approval before execution.",
                )
                .put("parameters", parameters)
                .apply {
                    if (strict) {
                        put("strict", true)
                    }
                }

        return JSONArray().put(JSONObject().put("type", "function").put("function", function))
    }
}
