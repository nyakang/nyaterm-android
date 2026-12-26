package com.nyakang.nyaterm.core.diagnostics

import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.serialization.json.*

enum class DiagnosticLevel { DEBUG, INFO, WARN, ERROR }
enum class DiagnosticModule { APP, SSH, TERMINAL, FILES, SERVICE, AI, STORAGE }

/** Only code-owned events and numeric fields cross the logging boundary. Never pass user text. */
enum class DiagnosticEvent(val module: DiagnosticModule, val level: DiagnosticLevel = DiagnosticLevel.INFO) {
    APP_STARTED(DiagnosticModule.APP),
    EVENTS_DROPPED(DiagnosticModule.APP, DiagnosticLevel.WARN),
    UNCAUGHT_EXCEPTION(DiagnosticModule.APP, DiagnosticLevel.ERROR),
    PROCESS_EXIT(DiagnosticModule.APP),
    EXIT_QUERY_FAILED(DiagnosticModule.APP, DiagnosticLevel.WARN),
    CONNECT_STARTED(DiagnosticModule.SSH),
    JUMP_STARTED(DiagnosticModule.SSH),
    HOST_KEY_REQUESTED(DiagnosticModule.SSH),
    HOST_KEY_RESULT(DiagnosticModule.SSH),
    AUTHENTICATED(DiagnosticModule.SSH),
    CONNECT_FAILED(DiagnosticModule.SSH, DiagnosticLevel.ERROR),
    CONNECT_CANCELED(DiagnosticModule.SSH),
    SHELL_STARTED(DiagnosticModule.TERMINAL),
    SESSION_ENDED(DiagnosticModule.TERMINAL),
    SHELL_FAILED(DiagnosticModule.TERMINAL, DiagnosticLevel.ERROR),
    PORT_FORWARD_FAILED(DiagnosticModule.TERMINAL, DiagnosticLevel.ERROR),
    WRITE_FAILED(DiagnosticModule.TERMINAL, DiagnosticLevel.ERROR),
    OUTPUT_QUEUE_FULL(DiagnosticModule.TERMINAL, DiagnosticLevel.WARN),
    PTY_RESIZE_FAILED(DiagnosticModule.TERMINAL, DiagnosticLevel.WARN),
    PROBE_FAILED(DiagnosticModule.TERMINAL, DiagnosticLevel.DEBUG),
    EMULATOR_ERROR(DiagnosticModule.TERMINAL, DiagnosticLevel.ERROR),
    EMULATOR_WARN(DiagnosticModule.TERMINAL, DiagnosticLevel.WARN),
    EMULATOR_INFO(DiagnosticModule.TERMINAL),
    EMULATOR_DEBUG(DiagnosticModule.TERMINAL, DiagnosticLevel.DEBUG),
    SFTP_READY(DiagnosticModule.FILES),
    SFTP_FAILED(DiagnosticModule.FILES, DiagnosticLevel.ERROR),
    EXEC_FILE_READY(DiagnosticModule.FILES),
    EXEC_FILE_FAILED(DiagnosticModule.FILES, DiagnosticLevel.ERROR),
    TRANSFER_QUEUED(DiagnosticModule.FILES),
    TRANSFER_STARTED(DiagnosticModule.FILES),
    TRANSFER_FINISHED(DiagnosticModule.FILES),
    TRANSFER_CANCELED(DiagnosticModule.FILES),
    TRANSFER_RETRIED(DiagnosticModule.FILES),
    TRANSFER_FAILED(DiagnosticModule.FILES, DiagnosticLevel.ERROR),
    TRANSFER_CLEANUP_FAILED(DiagnosticModule.FILES, DiagnosticLevel.WARN),
    FILE_OPERATION_FAILED(DiagnosticModule.FILES, DiagnosticLevel.ERROR),
    EDITOR_FAILED(DiagnosticModule.FILES, DiagnosticLevel.ERROR),
    SERVICE_CREATED(DiagnosticModule.SERVICE),
    SERVICE_DESTROYED(DiagnosticModule.SERVICE),
    FOREGROUND_STARTED(DiagnosticModule.SERVICE),
    FOREGROUND_FAILED(DiagnosticModule.SERVICE, DiagnosticLevel.ERROR),
    HYPEROS_CAPABILITY(DiagnosticModule.SERVICE, DiagnosticLevel.DEBUG),
    HYPEROS_QUERY_FAILED(DiagnosticModule.SERVICE, DiagnosticLevel.DEBUG),
    REQUEST_STARTED(DiagnosticModule.AI, DiagnosticLevel.DEBUG),
    REQUEST_FINISHED(DiagnosticModule.AI),
    REQUEST_FAILED(DiagnosticModule.AI, DiagnosticLevel.ERROR),
    REQUEST_CANCELED(DiagnosticModule.AI),
    PROTOCOL_FALLBACK(DiagnosticModule.AI),
    AGENT_FAILED(DiagnosticModule.AI, DiagnosticLevel.ERROR),
    LOAD_FAILED(DiagnosticModule.STORAGE, DiagnosticLevel.ERROR),
    SAVE_FAILED(DiagnosticModule.STORAGE, DiagnosticLevel.ERROR),
    BACKUP_STARTED(DiagnosticModule.STORAGE),
    BACKUP_FINISHED(DiagnosticModule.STORAGE),
    BACKUP_FAILED(DiagnosticModule.STORAGE, DiagnosticLevel.ERROR),
}

enum class DiagnosticField {
    DURATION_MS, BYTES, TOTAL_BYTES, STATUS, HTTP_STATUS, ACCEPTED, PORT, HOPS,
    EXIT_CODE, COUNT, PROTOCOL, PERMISSION, SERVICE_KIND, DIRECTION,
    EXIT_TIMESTAMP, EXIT_REASON, PSS_KB, RSS_KB,
}

internal data class DiagnosticRecord(
    val generation: Long,
    val time: Long,
    val event: DiagnosticEvent,
    val operation: String?,
    val fields: Map<DiagnosticField, Long>,
    val error: JsonArray?,
)

/** Stack metadata only: exception messages, toString(), suppressed text and source contents are excluded. */
internal fun safeStack(error: Throwable): JsonArray {
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    return buildJsonArray {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth++ < 8 && seen.add(current)) {
            val cause = current
            add(buildJsonObject {
                put("type", cause.javaClass.name.take(160))
                put("frames", buildJsonArray {
                    cause.stackTrace.take(32).forEach { frame ->
                        add(buildJsonObject {
                            put("class", frame.className.take(160))
                            put("method", frame.methodName.take(100))
                            put("line", frame.lineNumber)
                        })
                    }
                })
            })
            current = cause.cause
        }
    }
}

internal fun DiagnosticRecord.encode(runId: String, build: JsonObject = buildJsonObject {}): String {
    fun json(stack: JsonArray?) = buildJsonObject {
        put("schema", 1)
        put("time", time)
        put("level", event.level.name)
        put("module", event.module.name)
        put("event", event.name)
        put("run", runId)
        put("build", build)
        operation?.let { put("operation", it) }
        put("fields", buildJsonObject { fields.forEach { (key, value) -> put(key.name, value) } })
        stack?.let { put("exception", it) }
    }.toString()
    var stack = error
    var line = json(stack)
    // Preserve valid JSON and at least the outer exception type when limiting large cause chains.
    while (line.toByteArray(Charsets.UTF_8).size > 16 * 1024 && stack != null) {
        stack = if (stack.size > 1) JsonArray(stack.dropLast(1)) else {
            val first = stack.first().jsonObject
            val frames = first["frames"]!!.jsonArray
            if (frames.isEmpty()) null else JsonArray(listOf(buildJsonObject {
                put("type", first["type"]!!)
                put("frames", JsonArray(frames.take(frames.size / 2)))
            }))
        }
        line = json(stack)
    }
    return line
}

/** No Android dependencies here, so domain tests can use a no-op logger before application startup. */
object Diagnostics {
    @Volatile internal var engine: DiagnosticEngine? = null

    fun record(
        event: DiagnosticEvent,
        operation: String? = null,
        error: Throwable? = null,
        fields: Map<DiagnosticField, Long> = emptyMap(),
    ) {
        // Logging must never replace a business exception or break a transport callback.
        try { engine?.record(event, operation, error, fields) } catch (_: Exception) { }
    }

    fun elapsedSince(startNanos: Long): Map<DiagnosticField, Long> =
        mapOf(DiagnosticField.DURATION_MS to ((System.nanoTime() - startNanos) / 1_000_000).coerceAtLeast(0))
}
