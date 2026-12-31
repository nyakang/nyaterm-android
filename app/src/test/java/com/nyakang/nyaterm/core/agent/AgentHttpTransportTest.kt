package com.nyakang.nyaterm.core.agent

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AgentHttpTransportTest {
    @Test fun httpAndHttpsAcceptLocalAndPublicProvidersWithoutDnsLookup() {
        val client = OpenAiCompatibleAgentClient()
        for (base in listOf("http://127.0.0.1:8080", "http://[::1]", "http://198.51.100.20",
            "http://provider.example", "https://provider.example")) {
            assertEquals("$base/v1/chat/completions", client.chatCompletionsEndpoint("$base/v1/"))
        }
    }

    @Test fun providerRespondsOverHttpWithoutAnyOptIn() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/chat/completions") { exchange ->
            exchange.use {
                it.requestBody.readBytes()
                val response = """{"choices":[{"message":{"content":"ok"}}]}""".toByteArray()
                it.responseHeaders.set("Content-Type", "application/json")
                it.sendResponseHeaders(200, response.size.toLong())
                it.responseBody.write(response)
            }
        }
        server.start()
        try {
            val result = withTimeout(5000) {
                OpenAiCompatibleAgentClient().complete(
                    AgentProviderSettings(baseUrl = "http://127.0.0.1:${server.address.port}/v1/", model = "test"),
                    null, listOf(AgentMessage(role = AgentMessageRole.USER, text = "hello")),
                    AgentTerminalContext("test", "test", "localhost", null, ""), {},
                )
            }
            assertEquals("ok", result.reply)
        } finally {
            server.stop(0)
        }
    }

    @Test fun rejectsInvalidSchemesAndEmbeddedCredentials() {
        for (base in listOf("ftp://example.org", "http://user:secret@example.org", "https://", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                OpenAiCompatibleAgentClient().chatCompletionsEndpoint(base)
            }
        }
    }

    @Test
    fun cancellationClosesAResponseThatNeverFinishes() = runBlocking {
        for (sendHeaders in listOf(false, true)) {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                try {
                    exchange.requestBody.readBytes()
                    if (sendHeaders) {
                        exchange.responseHeaders.set("Content-Type", "text/event-stream")
                        exchange.sendResponseHeaders(200, 0)
                        exchange.responseBody.write("data: ".toByteArray())
                        exchange.responseBody.flush()
                    }
                    started.countDown()
                    release.await(10, TimeUnit.SECONDS)
                } finally {
                    exchange.close()
                }
            }
            server.start()
            try {
                val request =
                    launch(Dispatchers.IO) {
                        AgentHttpTransport()
                            .execute(
                                "http://127.0.0.1:${server.address.port}/",
                                null,
                                "{}",
                                readStream = {
                                    it.readText()
                                    error("Must be canceled")
                                },
                                readJson = { error("Must be canceled") },
                            )
                    }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                withTimeout(2_000) { request.cancelAndJoin() }
                assertTrue(request.isCancelled)
            } finally {
                release.countDown()
                server.stop(0)
            }
        }
    }

    @Test fun errorResponseStopsReadingAfterPreviewWithoutWaitingForEof() = runBlocking {
        val release = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                exchange.requestBody.readBytes()
                exchange.sendResponseHeaders(500, 0)
                exchange.responseBody.write("x".repeat(4000).toByteArray())
                exchange.responseBody.flush()
                release.await(10, TimeUnit.SECONDS)
            } finally { exchange.close() }
        }
        server.start()
        try {
            withTimeout(2000) {
                try {
                    AgentHttpTransport().execute("http://127.0.0.1:${server.address.port}/", null, "{}",
                        { error("Not a successful response") }, { error("Not a successful response") })
                    fail()
                } catch (error: AgentHttpException) {
                    assertEquals(2000, error.message!!.length)
                }
            }
        } finally { release.countDown(); server.stop(0) }
    }

    @Test fun decodedResponseBudgetAppliesToUnknownLengthsAndGzip() = runBlocking {
        for (compressed in listOf(false, true)) {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                try {
                    exchange.requestBody.readBytes()
                    exchange.responseHeaders.set("Content-Type", "application/json")
                    if (compressed) exchange.responseHeaders.set("Content-Encoding", "gzip")
                    exchange.sendResponseHeaders(200, 0)
                    val output = if (compressed) java.util.zip.GZIPOutputStream(exchange.responseBody) else exchange.responseBody
                    output.use { sink ->
                        val chunk = ByteArray(64 * 1024) { 'x'.code.toByte() }
                        repeat(130) { sink.write(chunk) }
                    }
                } catch (_: java.io.IOException) {
                    // The bounded client closes the response as soon as the limit is reached.
                } finally { exchange.close() }
            }
            server.start()
            try {
                withTimeout(5000) {
                    try {
                        AgentHttpTransport().execute("http://127.0.0.1:${server.address.port}/", null, "{}",
                            { error("Not SSE") }, { error("Oversized JSON must not reach the decoder") })
                        fail()
                    } catch (_: AgentResponseTooLargeException) { }
                }
            } finally { server.stop(0) }
        }
    }

    @Test fun sizeFailureDoesNotNegotiateAnotherProtocolOrReturnAToolCall() = runBlocking {
        val requests = java.util.concurrent.atomic.AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                requests.incrementAndGet()
                exchange.requestBody.readBytes()
                exchange.responseHeaders.set("Content-Type", "text/event-stream")
                exchange.sendResponseHeaders(200, 0)
                fun delta(arguments: String): String {
                    val function = org.json.JSONObject().put("name", "terminal_exec").put("arguments", arguments)
                    val call = org.json.JSONObject().put("index", 0).put("id", "call-1").put("function", function)
                    return "data: " + org.json.JSONObject().put("choices", org.json.JSONArray().put(
                        org.json.JSONObject().put("delta", org.json.JSONObject().put("tool_calls", org.json.JSONArray().put(call))))) + "\n"
                }
                exchange.responseBody.write(delta("{\"command\":\"pwd\",\"reason\":\"").toByteArray())
                repeat(5) { exchange.responseBody.write(delta("x".repeat(16_000)).toByteArray()) }
                exchange.responseBody.write(delta("\"}").toByteArray())
            } catch (_: java.io.IOException) { } finally { exchange.close() }
        }
        server.start()
        try {
            withTimeout(5000) {
                try {
                    OpenAiCompatibleAgentClient().complete(
                        AgentProviderSettings(baseUrl = "http://127.0.0.1:${server.address.port}", model = "test"),
                        null, listOf(AgentMessage(role = AgentMessageRole.USER, text = "pwd")),
                        AgentTerminalContext("test", "test", "localhost", null, ""), {})
                    fail("Oversized tool arguments must not produce a proposal")
                } catch (_: AgentResponseTooLargeException) { }
                assertEquals(1, requests.get())
            }
        } finally { server.stop(0) }
    }
}
