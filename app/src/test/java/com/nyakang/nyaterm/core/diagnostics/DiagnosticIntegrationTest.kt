package com.nyakang.nyaterm.core.diagnostics

import com.nyakang.nyaterm.core.agent.AgentHttpException
import com.nyakang.nyaterm.core.agent.AgentHttpTransport
import com.nyakang.nyaterm.core.files.*
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiagnosticIntegrationTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun transferFailureRetainsStackAndCancellationIsNotAnError() = runBlocking {
        val engine = DiagnosticEngine(temporary.newFolder(), startWorker = false)
        val previous = Diagnostics.engine
        Diagnostics.engine = engine
        val manager = FileTransferManager()
        try {
            val failed = manager.enqueue(FileTransferDirection.DOWNLOAD, "private-file", RemotePath("/secret/path"), null) {
                throw IOException("private-transfer-marker")
            }
            withTimeout(5_000) { manager.tasks.first { tasks -> tasks.any { it.id == failed && it.status == FileTransferStatus.FAILED } } }
            val started = CompletableDeferred<Unit>()
            val canceled = manager.enqueue(FileTransferDirection.DOWNLOAD, "private-file", RemotePath("/secret/path"), null) {
                started.complete(Unit)
                awaitCancellation()
            }
            started.await()
            manager.cancel(canceled)
            withTimeout(5_000) { manager.tasks.first { tasks -> tasks.any { it.id == canceled && it.status == FileTransferStatus.CANCELED } } }
            val events = engine.readPage(null, DiagnosticModule.FILES, "", 0).entries
            assertEquals(1, events.count { it["event"]!!.jsonPrimitive.content == "TRANSFER_FAILED" })
            assertEquals(1, events.count { it["event"]!!.jsonPrimitive.content == "TRANSFER_CANCELED" })
            val failure = events.single { it["event"]!!.jsonPrimitive.content == "TRANSFER_FAILED" }
            assertTrue(failure.toString().contains("java.io.IOException"))
            assertTrue(events.count { it["operation"] == failure["operation"] } >= 3)
            assertFalse(events.toString().contains("private-transfer-marker"))
            assertFalse(events.toString().contains("/secret/path"))
        } finally {
            manager.close()
            Diagnostics.engine = previous
            engine.close()
        }
    }

    @Test fun httpFailureRecordsStatusAndDurationWithoutProviderBodyOrApiKey() = runBlocking {
        val engine = DiagnosticEngine(temporary.newFolder(), startWorker = false)
        val previous = Diagnostics.engine
        Diagnostics.engine = engine
        engine.setDetailed(true)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.close()
            val body = "{\"error\":{\"message\":\"private-provider-marker\"}}".toByteArray()
            exchange.sendResponseHeaders(401, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            try {
                AgentHttpTransport().execute("http://127.0.0.1:${server.address.port}/", "private-api-key", "{\"prompt\":\"private-prompt\"}",
                    { error("Unexpected success") }, { error("Unexpected success") })
                fail("Expected HTTP failure")
            } catch (_: AgentHttpException) { }
            val events = engine.readPage(null, DiagnosticModule.AI, "", 0).entries
            val failure = events.single { it["event"]!!.jsonPrimitive.content == "REQUEST_FAILED" }
            val fields = failure["fields"]!!.jsonObject
            assertEquals(401, fields["HTTP_STATUS"]!!.jsonPrimitive.int)
            assertTrue(fields["DURATION_MS"]!!.jsonPrimitive.long >= 0)
            assertEquals(2, events.count { it["operation"] == failure["operation"] })
            listOf("private-provider-marker", "private-api-key", "private-prompt", "127.0.0.1").forEach {
                assertFalse(events.toString().contains(it))
            }
        } finally {
            server.stop(0)
            Diagnostics.engine = previous
            engine.close()
        }
    }
}
