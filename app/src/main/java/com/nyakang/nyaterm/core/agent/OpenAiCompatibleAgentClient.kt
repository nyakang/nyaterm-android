package com.nyakang.nyaterm.core.agent

import com.nyakang.nyaterm.core.diagnostics.*

import java.io.BufferedReader
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class AgentProviderProtocolException(cause: Throwable? = null) :
    IllegalStateException("Provider returned an incompatible Chat Completions response", cause)

internal class AgentModelProtocolException(cause: Throwable? = null) :
    IllegalStateException("Model returned an invalid Agent response", cause)

internal class AgentHttpException(
    val statusCode: Int,
    val detail: String,
) : IllegalStateException(detail)

private enum class ProviderProtocolMode {
    UNKNOWN,
    NATIVE_STRICT,
    NATIVE_COMPAT,
    LEGACY_JSON,
}

class OpenAiCompatibleAgentClient : AgentCompletionClient {
    private val transport = AgentHttpTransport()
    private val protocolModes = ConcurrentHashMap<String, ProviderProtocolMode>()

    override suspend fun complete(
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply =
        withContext(Dispatchers.IO) {
            require(settings.model.isNotBlank()) { "Model is not configured" }
            val endpoint = chatCompletionsEndpoint(settings.baseUrl, settings.allowInsecureHttp)
            val key = "${settings.baseUrl.trim().trimEnd('/')}|${settings.model}"
            val requestMessages = historyWindow(messages, settings.historyMessageCount)
            val requestTerminal =
                terminal.copy(
                    transcript = terminal.transcript.takeLast(settings.terminalContextChars)
                )

            when (settings.protocolPreference) {
                AgentProtocolPreference.NATIVE_TOOL_CALLING ->
                    return@withContext completeNative(
                        endpoint = endpoint,
                        settings = settings,
                        apiKey = apiKey,
                        messages = requestMessages,
                        terminal = requestTerminal,
                        strict = false,
                        onPartialReply = onPartialReply,
                    )

                AgentProtocolPreference.LEGACY_JSON ->
                    return@withContext completeLegacy(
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
                ProviderProtocolMode.NATIVE_STRICT ->
                    completeNativeWithDowngrade(
                        key = key,
                        endpoint = endpoint,
                        settings = settings,
                        apiKey = apiKey,
                        messages = requestMessages,
                        terminal = requestTerminal,
                        strict = true,
                        onPartialReply = onPartialReply,
                    )

                ProviderProtocolMode.NATIVE_COMPAT ->
                    completeNativeWithDowngrade(
                        key = key,
                        endpoint = endpoint,
                        settings = settings,
                        apiKey = apiKey,
                        messages = requestMessages,
                        terminal = requestTerminal,
                        strict = false,
                        onPartialReply = onPartialReply,
                    )

                ProviderProtocolMode.LEGACY_JSON ->
                    completeLegacy(
                        endpoint = endpoint,
                        settings = settings,
                        apiKey = apiKey,
                        messages = requestMessages,
                        terminal = requestTerminal,
                        onPartialReply = onPartialReply,
                    )

                ProviderProtocolMode.UNKNOWN ->
                    negotiateProtocol(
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
        endpoint: AgentEndpoint,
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
                )
                .also {
                    protocolModes[key] = ProviderProtocolMode.NATIVE_STRICT
                }
        } catch (error: AgentHttpException) {
            when {
                isStrictCompatibilityError(error) -> {
                    Diagnostics.record(DiagnosticEvent.PROTOCOL_FALLBACK)
                    try {
                        return completeNative(
                                endpoint = endpoint,
                                settings = settings,
                                apiKey = apiKey,
                                messages = messages,
                                terminal = terminal,
                                strict = false,
                                onPartialReply = onPartialReply,
                            )
                            .also {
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

        Diagnostics.record(DiagnosticEvent.PROTOCOL_FALLBACK)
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

    private data class AgentEndpoint(
        val url: String,
        val resolvedAddresses: List<InetAddress>? = null,
    ) {
        val dns: okhttp3.Dns?
            get() = resolvedAddresses?.let { addresses ->
                object : okhttp3.Dns {
                    override fun lookup(hostname: String): List<InetAddress> = addresses.toList()
                }
            }
    }

    private suspend fun completeNativeWithDowngrade(
        key: String,
        endpoint: AgentEndpoint,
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
                Diagnostics.record(DiagnosticEvent.PROTOCOL_FALLBACK)
                try {
                    return completeNative(
                            endpoint = endpoint,
                            settings = settings,
                            apiKey = apiKey,
                            messages = messages,
                            terminal = terminal,
                            strict = false,
                            onPartialReply = onPartialReply,
                        )
                        .also {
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

        Diagnostics.record(DiagnosticEvent.PROTOCOL_FALLBACK)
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
        endpoint: AgentEndpoint,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        strict: Boolean,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        val requestBody =
            JSONObject()
                .put("model", settings.model)
                .put("temperature", 0.2)
                .put("stream", true)
                .put("messages", AgentNativeCodec.buildNativeMessages(messages, terminal))
                .put("tools", AgentNativeCodec.buildNativeTools(strict))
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
                AgentNativeCodec.readNativeStreaming(reader, onPartialReply)
            },
            readJson = { responseText ->
                AgentNativeCodec.readNativeComplete(responseText).also { reply ->
                    if (reply.reply.isNotBlank()) {
                        onPartialReply(reply.reply)
                    }
                }
            },
        )
    }

    private suspend fun completeLegacy(
        endpoint: AgentEndpoint,
        settings: AgentProviderSettings,
        apiKey: String?,
        messages: List<AgentMessage>,
        terminal: AgentTerminalContext,
        onPartialReply: (String) -> Unit,
    ): AgentModelReply {
        val requestBody =
            JSONObject()
                .put("model", settings.model)
                .put("temperature", 0.2)
                .put("stream", true)
                .put("messages", AgentLegacyCodec.buildLegacyMessages(messages, terminal))
                .toString()

        return executeRequest(
            endpoint = endpoint,
            apiKey = apiKey,
            requestBody = requestBody,
            readStream = { reader ->
                val content = AgentLegacyCodec.readLegacyStreamingContent(reader, onPartialReply)
                AgentLegacyCodec.parseLegacyReply(content).also { reply ->
                    onPartialReply(reply.reply)
                }
            },
            readJson = { responseText ->
                val content = AgentLegacyCodec.readLegacyCompleteContent(responseText)
                AgentLegacyCodec.parseLegacyReply(content).also { reply ->
                    onPartialReply(reply.reply)
                }
            },
        )
    }

    private suspend fun executeRequest(
        endpoint: AgentEndpoint,
        apiKey: String?,
        requestBody: String,
        readStream: (BufferedReader) -> AgentModelReply,
        readJson: (String) -> AgentModelReply,
    ): AgentModelReply = transport.execute(endpoint.url, apiKey, requestBody, readStream, readJson, endpoint.dns)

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

    private fun isStrictCompatibilityError(error: AgentHttpException): Boolean {
        if (error.statusCode !in COMPATIBILITY_STATUS_CODES) return false
        val detail = error.detail.lowercase()
        val feature =
            listOf(
                    "strict",
                    "parallel_tool_calls",
                    "parallel tool calls",
                    "structured output",
                )
                .any(detail::contains)
        return feature && compatibilityRejection(detail)
    }

    private fun isToolCompatibilityError(error: AgentHttpException): Boolean {
        if (error.statusCode !in COMPATIBILITY_STATUS_CODES) return false
        val detail = error.detail.lowercase()
        val feature =
            listOf(
                    "tools",
                    "tool_choice",
                    "tool choice",
                    "function calling",
                    "function_call",
                    "function call",
                )
                .any(detail::contains)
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
            )
            .any(detail::contains)

    private fun chatCompletionsEndpoint(baseUrl: String, allowInsecureHttp: Boolean): AgentEndpoint {
        val normalized = baseUrl.trim().trimEnd('/')
        require(normalized.isNotBlank()) { "Base URL is not configured" }
        val uri = URI(normalized)
        val scheme = uri.scheme?.lowercase()
        require(uri.userInfo == null) { "AI endpoint must not include credentials in the URL" }
        val addresses = if (scheme == "http") {
            require(allowInsecureHttp) {
                "AI endpoint must use HTTPS or an explicitly enabled local HTTP address"
            }
            resolveLocalNetworkHost(uri.host)
        } else {
            require(scheme == "https") {
                "AI endpoint must use HTTPS or an explicitly enabled local HTTP address"
            }
            null
        }
        return AgentEndpoint("$normalized/chat/completions", addresses)
    }

    private fun resolveLocalNetworkHost(host: String?): List<InetAddress> =
        resolveLocalNetworkHost(host) { value -> InetAddress.getAllByName(value).toList() }

    internal fun resolveLocalNetworkHost(
        host: String?,
        resolver: (String) -> List<InetAddress>,
    ): List<InetAddress> {
        val normalized = host
            ?.trim()
            ?.trimEnd('.')
            ?.removePrefix("[")
            ?.removeSuffix("]")
            ?.lowercase(Locale.ROOT)
        require(!normalized.isNullOrBlank()) { "AI endpoint host is missing" }
        val addresses = runCatching { resolver(normalized) }
            .getOrElse { throw IllegalArgumentException("Could not resolve local AI endpoint") }
        require(addresses.isNotEmpty() && addresses.all(::isLocalNetworkAddress)) {
            "HTTP AI endpoints must resolve only to local network addresses"
        }
        return addresses
    }

    internal fun isLocalNetworkAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isMulticastAddress) return false
        if (address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress) return true
        val bytes = (address as? Inet6Address)?.address ?: return false
        return bytes.isNotEmpty() && (bytes[0].toInt() and 0xff) in 0xfc..0xfd
    }

    private companion object {
        const val TERMINAL_TOOL_NAME = "terminal_exec"
        const val MAX_MESSAGE_CHARS = 12_000
        const val STREAM_UI_INTERVAL_NANOS = 40_000_000L
        val COMPATIBILITY_STATUS_CODES = setOf(400, 404, 422)
    }
}
