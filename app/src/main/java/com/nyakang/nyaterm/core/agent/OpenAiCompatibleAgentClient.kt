package com.nyakang.nyaterm.core.agent

import java.io.BufferedReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class AgentProviderProtocolException(
    cause: Throwable? = null,
) : IllegalStateException("Provider returned an incompatible Chat Completions response", cause)

internal class AgentModelProtocolException(
    cause: Throwable? = null,
) : IllegalStateException("Model returned an invalid Agent response", cause)

private class AgentHttpException(
    val statusCode: Int,
    val detail: String,
) : IllegalStateException(detail)

private enum class ProviderProtocolMode {
    UNKNOWN,
    NATIVE_STRICT,
    NATIVE_COMPAT,
    LEGACY_JSON,
}

private data class NativeToolCallAccumulator(
    var id: String? = null,
    var name: String? = null,
    val arguments: StringBuilder = StringBuilder(),
)

class OpenAiCompatibleAgentClient {
    private val protocolModes = ConcurrentHashMap<String, ProviderProtocolMode>()

    suspend fun complete(
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit = {},
    ): AgentModelReply = withContext(Dispatchers.IO) {
        require(settings.model.isNotBlank()) { "Model is not configured" }
        val endpoint = chatCompletionsEndpoint(settings.baseUrl)
        val key = "${settings.baseUrl.trim().trimEnd('/')}|${settings.model}"
        val requestMessages = historyWindow(messages, settings.historyMessageCount)
        val requestTerminal = terminal.copy(
            transcript = terminal.transcript.takeLast(settings.terminalContextChars),
        )

        when (settings.protocolPreference) {
            AgentProtocolPreference.NATIVE_TOOL_CALLING -> return@withContext completeNative(
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                strict = false,
                onPartialReply = onPartialReply,
            )

            AgentProtocolPreference.LEGACY_JSON -> return@withContext completeLegacy(
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                onPartialReply = onPartialReply,
            )

            AgentProtocolPreference.AUTO -> Unit
        }

        when (protocolModes[key] ?: ProviderProtocolMode.UNKNOWN) {
            ProviderProtocolMode.NATIVE_STRICT -> completeNativeWithDowngrade(
                key = key,
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                strict = true,
                onPartialReply = onPartialReply,
            )

            ProviderProtocolMode.NATIVE_COMPAT -> completeNativeWithDowngrade(
                key = key,
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                strict = false,
                onPartialReply = onPartialReply,
            )

            ProviderProtocolMode.LEGACY_JSON -> completeLegacy(
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                onPartialReply = onPartialReply,
            )

            ProviderProtocolMode.UNKNOWN -> negotiateProtocol(
                key = key,
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = requestMessages,
                terminal = requestTerminal,
                onPartialReply = onPartialReply,
            )
        }
    }

    private suspend fun negotiateProtocol(
        key: String,
        endpoint: String,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        try {
            return completeNative(
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = messages,
                terminal = terminal,
                strict = true,
                onPartialReply = onPartialReply,
            ).also {
                protocolModes[key] = ProviderProtocolMode.NATIVE_STRICT
            }
        } catch (error: AgentHttpException) {
            when {
                isStrictCompatibilityError(error) -> {
                    try {
                        return completeNative(
                            endpoint = endpoint,
                            settings = settings,
                            apiKey = apiKey,
                            messages = messages,
                            terminal = terminal,
                            strict = false,
                            onPartialReply = onPartialReply,
                        ).also {
                            protocolModes[key] = ProviderProtocolMode.NATIVE_COMPAT
                        }
                    } catch (compatError: AgentHttpException) {
                        if (!isToolCompatibilityError(compatError)) throw compatError
                    }
                }

                isToolCompatibilityError(error) -> Unit
                else -> throw error
            }
        }

        protocolModes[key] = ProviderProtocolMode.LEGACY_JSON
        return completeLegacy(
            endpoint = endpoint,
            settings = settings,
            apiKey = apiKey,
            messages = messages,
            terminal = terminal,
            onPartialReply = onPartialReply,
        )
    }

    private suspend fun completeNativeWithDowngrade(
        key: String,
        endpoint: String,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        strict: Boolean,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        try {
            return completeNative(
                endpoint = endpoint,
                settings = settings,
                apiKey = apiKey,
                messages = messages,
                terminal = terminal,
                strict = strict,
                onPartialReply = onPartialReply,
            )
        } catch (error: AgentHttpException) {
            if (strict && isStrictCompatibilityError(error)) {
                try {
                    return completeNative(
                        endpoint = endpoint,
                        settings = settings,
                        apiKey = apiKey,
                        messages = messages,
                        terminal = terminal,
                        strict = false,
                        onPartialReply = onPartialReply,
                    ).also {
                        protocolModes[key] = ProviderProtocolMode.NATIVE_COMPAT
                    }
                } catch (compatError: AgentHttpException) {
                    if (!isToolCompatibilityError(compatError)) {
                        throw compatError
                    }
                }
            }
            if (!isToolCompatibilityError(error)) throw error
        }

        protocolModes[key] = ProviderProtocolMode.LEGACY_JSON
        return completeLegacy(
            endpoint = endpoint,
            settings = settings,
            apiKey = apiKey,
            messages = messages,
            terminal = terminal,
            onPartialReply = onPartialReply,
        )
    }

    private suspend fun completeNative(
        endpoint: String,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        strict: Boolean,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        val requestBody = JSONObject()
            .put("model", settings.model)
            .put("temperature", 0.2)
            .put("stream", true)
            .put("messages", buildNativeMessages(messages, terminal))
            .put("tools", buildNativeTools(strict))
            .apply {
                if (strict) {
                    put("parallel_tool_calls", false)
                }
            }
            .toString()

        return executeRequest(
            endpoint = endpoint,
            apiKey = apiKey,
            requestBody = requestBody,
            readStream = { reader ->
                readNativeStreaming(reader, onPartialReply)
            },
            readJson = { responseText ->
                readNativeComplete(responseText).also { reply ->
                    if (reply.reply.isNotBlank()) {
                        onPartialReply(reply.reply)
                    }
                }
            },
        )
    }

    private suspend fun completeLegacy(
        endpoint: String,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        val requestBody = JSONObject()
            .put("model", settings.model)
            .put("temperature", 0.2)
            .put("stream", true)
            .put("messages", buildLegacyMessages(messages, terminal))
            .toString()

        return executeRequest(
            endpoint = endpoint,
            apiKey = apiKey,
            requestBody = requestBody,
            readStream = { reader ->
                val content = readLegacyStreamingContent(reader, onPartialReply)
                parseLegacyReply(content).also { reply ->
                    onPartialReply(reply.reply)
                }
            },
            readJson = { responseText ->
                val content = readLegacyCompleteContent(responseText)
                parseLegacyReply(content).also { reply ->
                    onPartialReply(reply.reply)
                }
            },
        )
    }

    private suspend fun executeRequest(
        endpoint: String,
        apiKey: String?,
        requestBody: String,
        readStream: (BufferedReader) -> AgentModelReply,
        readJson: (String) -> AgentModelReply,
    ): AgentModelReply {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream, application/json")
            if (!apiKey.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }
        val cancellationHandle = currentCoroutineContext().job.invokeOnCompletion { error ->
            if (error is CancellationException) {
                connection.disconnect()
            }
        }

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(requestBody)
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val responseText = connection.errorStream
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()
                throw AgentHttpException(
                    statusCode = responseCode,
                    detail = providerErrorDetail(responseText)
                        ?: "AI request failed with HTTP $responseCode",
                )
            }

            val contentType = connection.contentType.orEmpty().lowercase()
            val reader = connection.inputStream.bufferedReader(Charsets.UTF_8)
            return if ("text/event-stream" in contentType) {
                readStream(reader)
            } else {
                val responseText = reader.use { it.readText() }
                if (looksLikeSse(responseText)) {
                    readStream(StringReader(responseText).buffered())
                } else {
                    readJson(responseText)
                }
            }
        } finally {
            cancellationHandle.dispose()
            connection.disconnect()
        }
    }

    private fun readNativeStreaming(
        reader: BufferedReader,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        val content = StringBuilder()
        val toolCalls = linkedMapOf<Int, NativeToolCallAccumulator>()
        var lastEmittedReply = ""
        var lastEmitNanos = 0L

        try {
            reader.useLines { lines ->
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
                        content.append(contentValue)
                        val partial = content.toString()
                        val now = System.nanoTime()
                        if (
                            partial != lastEmittedReply &&
                            (lastEmitNanos == 0L || now - lastEmitNanos >= STREAM_UI_INTERVAL_NANOS)
                        ) {
                            onPartialReply(partial)
                            lastEmittedReply = partial
                            lastEmitNanos = now
                        }
                    }

                    val callDeltas = delta.optJSONArray("tool_calls") ?: continue
                    for (index in 0 until callDeltas.length()) {
                        val callDelta = callDeltas.getJSONObject(index)
                        val callIndex = callDelta.optInt("index", index)
                        val accumulator = toolCalls.getOrPut(callIndex) {
                            NativeToolCallAccumulator()
                        }
                        callDelta.optString("id")
                            .takeIf(String::isNotBlank)
                            ?.let { accumulator.id = it }

                        val function = callDelta.optJSONObject("function") ?: continue
                        function.optString("name")
                            .takeIf(String::isNotBlank)
                            ?.let { accumulator.name = it }
                        val arguments = function.optString("arguments")
                        if (arguments.isNotEmpty()) {
                            accumulator.arguments.append(arguments)
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }

        val reply = buildNativeReply(content.toString(), toolCalls)
        if (reply.reply.isNotBlank() && reply.reply != lastEmittedReply) {
            onPartialReply(reply.reply)
        }
        return reply
    }

    private fun readNativeComplete(responseText: String): AgentModelReply {
        try {
            val payload = JSONObject(responseText)
            val choices = payload.getJSONArray("choices")
            require(choices.length() > 0)
            val message = choices.getJSONObject(0).getJSONObject("message")
            val rawContent = message.opt("content")
            val content = if (rawContent == null || rawContent === JSONObject.NULL) {
                ""
            } else {
                rawContent as? String ?: throw IllegalStateException("Assistant content is not text")
            }

            val toolCalls = linkedMapOf<Int, NativeToolCallAccumulator>()
            val calls = message.optJSONArray("tool_calls")
            if (calls != null) {
                for (index in 0 until calls.length()) {
                    val call = calls.getJSONObject(index)
                    val function = call.getJSONObject("function")
                    toolCalls[index] = NativeToolCallAccumulator(
                        id = call.optString("id").takeIf(String::isNotBlank),
                        name = function.optString("name").takeIf(String::isNotBlank),
                        arguments = StringBuilder(function.optString("arguments")),
                    )
                }
            }
            return buildNativeReply(content, toolCalls)
        } catch (error: AgentProviderProtocolException) {
            throw error
        } catch (error: Throwable) {
            throw AgentProviderProtocolException(error)
        }
    }

    private fun buildNativeReply(
        content: String,
        toolCalls: Map<Int, NativeToolCallAccumulator>,
    ): AgentModelReply {
        if (toolCalls.size > 1) {
            throw AgentProviderProtocolException(
                IllegalStateException("NyaTerm currently accepts one terminal tool call per model step")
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

        val callId = call.id?.takeIf(String::isNotBlank)
            ?: throw AgentProviderProtocolException(
                IllegalStateException("Tool call did not include an id")
            )
        val toolName = call.name?.takeIf(String::isNotBlank)
            ?: throw AgentProviderProtocolException(
                IllegalStateException("Tool call did not include a function name")
            )
        if (toolName != TERMINAL_TOOL_NAME) {
            throw AgentProviderProtocolException(
                IllegalStateException("Unsupported tool call: $toolName")
            )
        }

        val arguments = try {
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

    private fun buildNativeMessages(
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): JSONArray = JSONArray().apply {
        put(
            JSONObject()
                .put("role", "system")
                .put("content", nativeSystemPrompt(terminal))
        )

        messages.forEach { message ->
            when (message.role) {
                AgentMessageRole.USER -> put(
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
                        val arguments = JSONObject()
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
                                        .takeIf(String::isNotBlank)
                                        ?: JSONObject.NULL,
                                )
                                .put(
                                    "tool_calls",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("id", toolCallId)
                                            .put("type", "function")
                                            .put(
                                                "function",
                                                JSONObject()
                                                    .put("name", TERMINAL_TOOL_NAME)
                                                    .put("arguments", arguments)
                                            )
                                    )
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
                                    "[Terminal tool result]\n${message.text.take(MAX_MESSAGE_CHARS)}"
                                )
                        )
                    }
                }
            }
        }
    }

    private fun buildNativeTools(strict: Boolean): JSONArray {
        val parameters = JSONObject()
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
                                "Exactly one non-interactive shell command to run through an independent SSH exec channel."
                            )
                    )
                    .put(
                        "reason",
                        JSONObject()
                            .put("type", "string")
                            .put(
                                "description",
                                "A short user-facing explanation of why this command is the next required step."
                            )
                    )
            )
            .put("required", JSONArray().put("command").put("reason"))
            .put("additionalProperties", false)

        val function = JSONObject()
            .put("name", TERMINAL_TOOL_NAME)
            .put(
                "description",
                "Inspect or operate the currently selected terminal. NyaTerm applies its own local risk policy and may require user approval before execution."
            )
            .put("parameters", parameters)
            .apply {
                if (strict) {
                    put("strict", true)
                }
            }

        return JSONArray().put(
            JSONObject()
                .put("type", "function")
                .put("function", function)
        )
    }

    private fun buildLegacyMessages(
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
    ): JSONArray = JSONArray().apply {
        put(
            JSONObject()
                .put("role", "system")
                .put("content", legacySystemPrompt(terminal))
        )
        messages.forEach { message ->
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

    internal fun historyWindow(messages: List<AgentMessage>, maxMessages: Int): List<AgentMessage> {
        if (messages.size <= maxMessages) return messages
        var start = messages.size - maxMessages
        val first = messages[start]
        if (first.role == AgentMessageRole.TOOL && !first.toolCallId.isNullOrBlank() && start > 0) {
            val previous = messages[start - 1]
            if (previous.command?.toolCallId == first.toolCallId) {
                start--
            }
        }
        return messages.subList(start, messages.size)
    }

    private fun nativeSystemPrompt(terminal: AgentTerminalContext): String = """
        You are NyaTerm Agent, a terminal-aware assistant embedded in an Android SSH client.
        You help the user understand and operate the selected SSH host.
        Commands use independent non-interactive SSH exec channels. Each command starts in the
        reported working directory, or the login directory when unknown. Commands do not share
        shell state or inherit exports, aliases, virtual environments, or prior cd commands.
        Include required environment setup in each command. Do not start interactive programs.
        A timeout does not guarantee the remote process stopped; inspect before retrying.

        Tool and safety contract:
        - Use the terminal_exec tool whenever the user's task requires terminal data or a shell action.
        - Do not merely describe a command you could run when terminal data is required; call terminal_exec instead.
        - Call at most one terminal tool per assistant step. After the tool result arrives, decide the next step.
        - Prefer inspection/read-only commands before mutating commands.
        - NyaTerm independently classifies every command. Safe inspection may run automatically; mutating, dangerous, or sensitive reads can require explicit user approval.
        - Never hide destructive behavior inside aliases, encoded payloads, shell substitutions, downloaded scripts, or obfuscated commands.
        - Do not request secrets, print credentials, or read likely secret files unless the user explicitly asks and it is necessary.
        - Never claim a command ran unless you received a terminal tool result for it.
        - When no tool is needed, answer the user directly.
        - User-facing assistant text is Markdown. Keep it concise and do not expose internal tool protocol details.

        Current terminal:
        session: ${terminal.title}
        destination: ${terminal.destination}
        cwd: ${terminal.currentDirectory ?: "unknown"}

        Recent terminal transcript:
        --- terminal ---
        ${terminal.transcript}
        --- end terminal ---
    """.trimIndent()

    private fun legacySystemPrompt(terminal: AgentTerminalContext): String = """
        You are NyaTerm Agent, a terminal-aware assistant embedded in an Android SSH client.
        You help the user understand and operate the selected SSH host.
        Commands use independent non-interactive SSH exec channels. Each command starts in the
        reported working directory, or the login directory when unknown. Commands do not share
        shell state or inherit exports, aliases, virtual environments, or prior cd commands.
        Include required environment setup in each command. Do not start interactive programs.
        A timeout does not guarantee the remote process stopped; inspect before retrying.

        Safety and execution contract:
        - You cannot execute commands yourself. You may only propose one shell command at a time.
        - NyaTerm may automatically execute commands that its local policy classifies as read-only inspection.
        - Commands that may mutate state, are dangerous, or read sensitive data require explicit user approval.
        - Prefer inspection/read-only commands before mutating commands.
        - Never hide destructive behavior inside aliases, encoded payloads, shell substitutions, downloaded scripts, or obfuscated commands.
        - If a task can be answered from the terminal context without a command, do so.
        - When the task needs terminal data, return the next command in the command field instead of merely telling the user that you could run it.
        - After NyaTerm sends a terminal tool result, use it to decide the next step.
        - The reply field is user-facing Markdown. Never put the JSON envelope or duplicate shell commands inside reply.

        Compatibility response format:
        Return ONLY one valid JSON object with this exact shape:
        {
          "reply": "concise Markdown explanation for the user",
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
        ${terminal.transcript}
        --- end terminal ---
    """.trimIndent()

    private fun readLegacyCompleteContent(responseText: String): String = try {
        val payload = JSONObject(responseText)
        val choices = payload.getJSONArray("choices")
        require(choices.length() > 0)
        val message = choices.getJSONObject(0).getJSONObject("message")
        val rawContent = message.get("content")
        require(rawContent is String)
        rawContent.trim().also {
            require(it.isNotBlank())
        }
    } catch (error: Throwable) {
        throw AgentProviderProtocolException(error)
    }

    private fun readLegacyStreamingContent(
        reader: BufferedReader,
        onPartialReply: (String) -> Unit,
    ): String {
        val content = StringBuilder()
        var lastEmittedReply = ""
        var lastEmitNanos = 0L

        try {
            reader.useLines { lines ->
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

                    content.append(value)
                    val partial = extractPartialJsonStringField(content, "reply") ?: continue
                    if (partial == lastEmittedReply) continue
                    val now = System.nanoTime()
                    if (lastEmitNanos == 0L || now - lastEmitNanos >= STREAM_UI_INTERVAL_NANOS) {
                        onPartialReply(partial)
                        lastEmittedReply = partial
                        lastEmitNanos = now
                    }
                }
            }
        } catch (error: CancellationException) {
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
        return result
    }

    private fun parseLegacyReply(raw: String): AgentModelReply {
        try {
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
                protocol = AgentModelProtocol.LEGACY_JSON,
            )
        } catch (error: AgentModelProtocolException) {
            throw error
        } catch (error: Throwable) {
            throw AgentModelProtocolException(error)
        }
    }

    private fun extractPartialJsonStringField(
        source: CharSequence,
        field: String,
    ): String? {
        val marker = "\"$field\""
        val markerIndex = source.indexOf(marker)
        if (markerIndex < 0) return null

        var cursor = markerIndex + marker.length
        while (cursor < source.length && source[cursor].isWhitespace()) cursor++
        if (cursor >= source.length || source[cursor] != ':') return null
        cursor++
        while (cursor < source.length && source[cursor].isWhitespace()) cursor++
        if (cursor >= source.length || source[cursor] != '"') return null
        cursor++

        return buildString {
            while (cursor < source.length) {
                when (val char = source[cursor++]) {
                    '"' -> return@buildString
                    '\\' -> {
                        if (cursor >= source.length) return@buildString
                        when (val escaped = source[cursor++]) {
                            '"', '\\', '/' -> append(escaped)
                            'b' -> append('\b')
                            'f' -> append('\u000C')
                            'n' -> append('\n')
                            'r' -> append('\r')
                            't' -> append('\t')
                            'u' -> {
                                if (cursor + 4 > source.length) return@buildString
                                val hex = source.subSequence(cursor, cursor + 4).toString()
                                val codePoint = hex.toIntOrNull(16) ?: return@buildString
                                append(codePoint.toChar())
                                cursor += 4
                            }
                            else -> return@buildString
                        }
                    }
                    else -> append(char)
                }
            }
        }
    }

    private fun providerErrorDetail(responseText: String): String? =
        runCatching {
            JSONObject(responseText)
                .optJSONObject("error")
                ?.optString("message")
                ?.takeIf(String::isNotBlank)
        }.getOrNull()
            ?: responseText.trim()
                .take(MAX_PROVIDER_ERROR_CHARS)
                .takeIf(String::isNotBlank)

    private fun isStrictCompatibilityError(error: AgentHttpException): Boolean {
        if (error.statusCode !in COMPATIBILITY_STATUS_CODES) return false
        val detail = error.detail.lowercase()
        val feature = listOf(
            "strict",
            "parallel_tool_calls",
            "parallel tool calls",
            "structured output",
        ).any(detail::contains)
        return feature && compatibilityRejection(detail)
    }

    private fun isToolCompatibilityError(error: AgentHttpException): Boolean {
        if (error.statusCode !in COMPATIBILITY_STATUS_CODES) return false
        val detail = error.detail.lowercase()
        val feature = listOf(
            "tools",
            "tool_choice",
            "tool choice",
            "function calling",
            "function_call",
            "function call",
        ).any(detail::contains)
        return feature && compatibilityRejection(detail)
    }

    private fun compatibilityRejection(detail: String): Boolean =
        listOf(
            "unsupported",
            "not supported",
            "unknown",
            "unrecognized",
            "unexpected",
            "not permitted",
            "extra inputs",
            "invalid parameter",
        ).any(detail::contains)

    private fun looksLikeSse(responseText: String): Boolean =
        responseText.trimStart().startsWith("data:")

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
        const val TERMINAL_TOOL_NAME = "terminal_exec"
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 90_000
        const val MAX_MESSAGE_CHARS = 12_000
        const val MAX_PROVIDER_ERROR_CHARS = 2_000
        const val STREAM_UI_INTERVAL_NANOS = 40_000_000L
        val COMPATIBILITY_STATUS_CODES = setOf(400, 404, 422)
    }
}
