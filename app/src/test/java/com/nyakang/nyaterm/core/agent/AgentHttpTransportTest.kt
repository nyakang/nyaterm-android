package com.nyakang.nyaterm.core.agent

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AgentHttpTransportTest {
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
}
