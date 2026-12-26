package com.nyakang.nyaterm.core.agent

import com.nyakang.nyaterm.core.diagnostics.*

import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Owns cancellation of both response headers and the streaming response body. */
internal class AgentHttpTransport(private val client: OkHttpClient = defaultClient) {
    suspend fun execute(
        endpoint: String,
        apiKey: String?,
        body: String,
        readStream: (BufferedReader) -> AgentModelReply,
        readJson: (String) -> AgentModelReply,
        dns: okhttp3.Dns? = null,
    ): AgentModelReply =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val operation = java.util.UUID.randomUUID().toString()
                val startedAt = System.nanoTime()
                var httpStatus: Int? = null
                Diagnostics.record(DiagnosticEvent.REQUEST_STARTED, operation)
                val request =
                    Request.Builder()
                        .url(endpoint)
                        .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("Accept", "text/event-stream, application/json")
                        .apply {
                            if (!apiKey.isNullOrBlank()) header("Authorization", "Bearer $apiKey")
                        }
                        .build()
                val call = (dns?.let { client.newBuilder().dns(it).build() } ?: client).newCall(request)
                val closer =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            awaitCancellation()
                        } finally {
                            call.cancel()
                        }
                    }
                try {
                    runInterruptible {
                        call.execute().use { response ->
                            httpStatus = response.code
                            val responseBody =
                                checkNotNull(response.body) { "Provider returned no response body" }
                            if (!response.isSuccessful) {
                                val detail =
                                    responseBody.charStream().use { reader ->
                                        val chars = CharArray(2_000)
                                        var count = 0
                                        while (count < chars.size) {
                                            val read = reader.read(chars, count, chars.size - count)
                                            if (read < 0) break
                                            count += read
                                        }
                                        String(chars, 0, count)
                                    }
                                val message =
                                    runCatching {
                                            JSONObject(detail)
                                                .optJSONObject("error")
                                                ?.optString("message")
                                        }
                                        .getOrNull()
                                        ?.takeIf(String::isNotBlank)
                                        ?: detail.trim().takeIf(String::isNotBlank)
                                        ?: "AI request failed with HTTP ${response.code}"
                                throw AgentHttpException(response.code, message)
                            }
                            if (responseBody.contentLength() > AgentResponseLimits.BYTES)
                                throw AgentResponseTooLargeException()
                            val source = object : ForwardingSource(responseBody.source()) {
                                private var received = 0L
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    val count = super.read(sink, minOf(byteCount,
                                        AgentResponseLimits.BYTES - received + 1))
                                    if (count > 0) received += count
                                    if (received > AgentResponseLimits.BYTES) throw AgentResponseTooLargeException()
                                    return count
                                }
                            }.buffer()
                            val boundedBody = object : ResponseBody() {
                                override fun contentType() = responseBody.contentType()
                                override fun contentLength() = responseBody.contentLength()
                                override fun source() = source
                            }
                            val reader = boundedBody.charStream().buffered()
                            if (responseBody.contentType()?.subtype == "event-stream")
                                readStream(reader)
                            else {
                                val text = reader.readText()
                                if (text.trimStart().startsWith("data:"))
                                    readStream(StringReader(text).buffered())
                                else readJson(text)
                            }
                        }
                    }
                        .also {
                            currentCoroutineContext().ensureActive()
                            Diagnostics.record(DiagnosticEvent.REQUEST_FINISHED, operation,
                                fields = Diagnostics.elapsedSince(startedAt) + mapOf(DiagnosticField.HTTP_STATUS to (httpStatus ?: 0).toLong()))
                        }
                } catch (error: Exception) {
                    val canceled = !currentCoroutineContext().isActive || error is kotlinx.coroutines.CancellationException
                    Diagnostics.record(
                        if (canceled) DiagnosticEvent.REQUEST_CANCELED else DiagnosticEvent.REQUEST_FAILED,
                        operation, if (canceled) null else error,
                        Diagnostics.elapsedSince(startedAt) + mapOf(DiagnosticField.HTTP_STATUS to (httpStatus ?: 0).toLong()),
                    )
                    // Closing the socket reports IOException; preserve coroutine cancellation.
                    currentCoroutineContext().ensureActive()
                    throw error
                } finally {
                    withContext(NonCancellable) { closer.cancelAndJoin() }
                }
            }
        }

    private companion object {
        val defaultClient =
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .callTimeout(3, TimeUnit.MINUTES)
                .followRedirects(false)
                .build()
    }
}
