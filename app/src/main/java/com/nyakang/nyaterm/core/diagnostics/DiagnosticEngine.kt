package com.nyakang.nyaterm.core.diagnostics

import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*

internal data class DiagnosticState(
    val enabled: Boolean,
    val detailedSeconds: Long = 0,
    val bytes: Long = 0,
    val dropped: Long = 0,
    val storageFailed: Boolean = false,
)

internal data class DiagnosticPage(val entries: List<JsonObject>, val hasMore: Boolean)

/** Single bounded writer. Public storage operations are called from Dispatchers.IO. */
internal class DiagnosticEngine(
    private val directory: File,
    initiallyEnabled: Boolean = true,
    private val build: JsonObject = buildJsonObject {},
    private val wallTime: () -> Long = System::currentTimeMillis,
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000 },
    private val logcat: (DiagnosticLevel, String) -> Unit = { _, _ -> },
    private val persistEnabled: (Boolean) -> Unit = {},
    private val advanceExitWatermark: (Long) -> Unit = {},
    private val fileLimit: Int = 1024 * 1024,
    private val queueCapacity: Int = 512,
    startWorker: Boolean = true,
) : AutoCloseable {
    private val runId = UUID.randomUUID().toString()
    private val aliasSalt = UUID.randomUUID().toString()
    private val lock = Any()
    private val crashLock = Any()
    private val queue = ArrayBlockingQueue<DiagnosticRecord>(queueCapacity)
    private val generation = AtomicLong()
    private val dropped = AtomicLong()
    private var reportedDropped = 0L
    @Volatile private var enabled = initiallyEnabled
    @Volatile private var detailedUntil = 0L
    @Volatile private var storageFailed = false
    private val _state = MutableStateFlow(DiagnosticState(initiallyEnabled))
    val state = _state.asStateFlow()
    private val executor = if (startWorker) Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "nyaterm-diagnostics").apply { isDaemon = true }
    } else null

    init {
        executor?.scheduleWithFixedDelay({ flush() }, 0, 1_000, TimeUnit.MILLISECONDS)
    }

    private fun alias(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest((aliasSalt + value).toByteArray(Charsets.UTF_8)).take(12)
        .joinToString("") { "%02x".format(it) }

    fun record(event: DiagnosticEvent, operation: String?, error: Throwable?, fields: Map<DiagnosticField, Long>) {
        val epoch = generation.get()
        if (!enabled || (event.level == DiagnosticLevel.DEBUG && monotonicMillis() >= detailedUntil)) return
        if (queue.remainingCapacity() == 0) {
            dropped.incrementAndGet()
            return
        }
        val record = DiagnosticRecord(epoch, wallTime(), event, operation?.let(::alias), fields.toMap(), error?.let(::safeStack))
        if (!queue.offer(record)) dropped.incrementAndGet()
    }

    fun setEnabled(value: Boolean) = synchronized(lock) {
        // Commit before changing the mode, so a failed settings write can be reported to the UI.
        persistEnabled(value)
        synchronized(crashLock) {
            generation.incrementAndGet()
            enabled = value
            detailedUntil = 0
            queue.clear()
        }
        // Do not collect exits that occurred while diagnostics were disabled.
        advanceExitWatermark(wallTime())
        publishState()
    }

    fun importExit(timestamp: Long, fields: Map<DiagnosticField, Long>, readWatermark: () -> Long) = synchronized(lock) {
        if (!enabled || timestamp <= readWatermark()) return@synchronized
        flush()
        record(DiagnosticEvent.PROCESS_EXIT, null, null, fields)
        flush()
        if (!storageFailed) advanceExitWatermark(timestamp)
    }

    fun setDetailed(value: Boolean) = synchronized(lock) {
        detailedUntil = if (value && enabled) monotonicMillis() + 30 * 60_000 else 0
        publishState()
    }

    fun flush() = synchronized(lock) {
        try {
            prepareDirectory()
            val batch = ArrayList<DiagnosticRecord>(queueCapacity)
            queue.drainTo(batch)
            val currentGeneration = generation.get()
            val count = dropped.get()
            val records = batch.filter { it.generation == currentGeneration && enabled }.toMutableList()
            if (enabled && count > reportedDropped) records.add(DiagnosticRecord(
                currentGeneration, wallTime(), DiagnosticEvent.EVENTS_DROPPED, null,
                mapOf(DiagnosticField.COUNT to count - reportedDropped), null,
            ))
            append(records)
            reportedDropped = count
            storageFailed = false
        } catch (_: Exception) {
            storageFailed = true
        }
        publishState()
    }

    private fun append(records: List<DiagnosticRecord>) {
        var output: java.io.FileOutputStream? = null
        var remaining = records.size
        try {
            var file = File(directory, "events-0.jsonl")
            var size = file.length()
            for (record in records) {
                val line = record.encode(runId, build)
                val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
                // Tiny limits are injectable for rotation tests; production always fits one record.
                if (size > 0 && size + bytes.size > fileLimit) {
                    output?.close()
                    output = null
                    rotate()
                    file = File(directory, "events-0.jsonl")
                    size = 0
                }
                if (output == null) {
                    repairTail(file)
                    output = java.io.FileOutputStream(file, true)
                }
                output.write(bytes)
                remaining--
                size += bytes.size
                // Never send raw messages or Throwable objects to the platform logger.
                try { logcat(record.event.level, line) } catch (_: Exception) { }
            }
        } catch (error: Exception) {
            dropped.addAndGet(remaining.toLong())
            throw error
        } finally {
            output?.close()
            if (records.isNotEmpty()) File(directory, "events-0.jsonl").setLastModified(wallTime())
        }
    }

    private fun repairTail(file: File) {
        if (!file.exists() || file.length() == 0L) return
        java.io.RandomAccessFile(file, "rw").use { access ->
            access.seek(access.length() - 1)
            if (access.read() == 10) return
            var position = access.length() - 1
            while (position >= 0) {
                access.seek(position)
                if (access.read() == 10) break
                position--
            }
            access.setLength(position + 1)
        }
    }

    private fun rotate() {
        val oldest = File(directory, "events-4.jsonl")
        if (oldest.exists()) check(oldest.delete())
        for (index in 3 downTo 0) {
            val from = File(directory, "events-$index.jsonl")
            if (from.exists()) check(from.renameTo(File(directory, "events-${index + 1}.jsonl")))
        }
    }

    private fun prepareDirectory() {
        check(directory.isDirectory || directory.mkdirs())
        val cutoff = wallTime() - RETENTION_MS
        eventFiles().filter { file ->
            val firstTime = if (file.isFile) file.bufferedReader().use { reader ->
                try {
                    reader.readLine()?.let { Json.parseToJsonElement(it).jsonObject["time"]?.jsonPrimitive?.longOrNull }
                } catch (_: Exception) { null }
            } else null
            (firstTime ?: file.lastModified()) < cutoff
        }.forEach { check(it.delete()) }
        synchronized(crashLock) { pruneCrashes() }
    }

    private fun eventFiles() = (directory.listFiles() ?: emptyArray())
        .filter { it.name.matches(Regex("events-[0-4]\\.jsonl")) }

    private fun crashFiles() = (directory.listFiles() ?: emptyArray())
        .filter { it.name.startsWith("crash-") && it.extension == "jsonl" }
        .sortedByDescending { it.lastModified() }

    private fun pruneCrashes() {
        val cutoff = wallTime() - RETENTION_MS
        crashFiles().forEachIndexed { index, file ->
            if (index >= 3 || file.lastModified() < cutoff) check(file.delete())
        }
    }

    /** Independent of the ordinary writer lock and queue; always best effort. */
    fun captureCrash(error: Throwable) {
        val epoch = generation.get()
        if (!enabled) return
        try {
            val record = DiagnosticRecord(epoch, wallTime(), DiagnosticEvent.UNCAUGHT_EXCEPTION, null, emptyMap(), safeStack(error))
            synchronized(crashLock) {
                if (!enabled || epoch != generation.get()) return
                check(directory.isDirectory || directory.mkdirs())
                File(directory, "crash-${UUID.randomUUID()}.jsonl").apply {
                    writeText(record.encode(runId, build) + "\n")
                    setLastModified(wallTime())
                }
                pruneCrashes()
            }
        } catch (_: Throwable) {
            // In particular, OOM and a broken filesystem must not prevent the original handler.
        }
    }

    fun clear() = synchronized(lock) {
        synchronized(crashLock) {
            generation.incrementAndGet()
            queue.clear()
            advanceExitWatermark(wallTime())
            (eventFiles() + crashFiles()).forEach { check(it.delete()) }
            dropped.set(0)
            reportedDropped = 0
        }
        storageFailed = false
        publishState()
    }

    fun readPage(level: DiagnosticLevel?, module: DiagnosticModule?, query: String, page: Int): DiagnosticPage = synchronized(lock) {
        flush()
        val skip = page.coerceAtLeast(0).toLong() * 100
        // Keep only the requested 101 records; stream the bounded on-disk history.
        val matches = ArrayList<JsonObject>(101)
        var seen = 0L
        for (file in eventFiles().sortedBy { it.name }) {
            visitDiagnosticEntries(file) { entry ->
                if ((level == null || entry["level"]?.jsonPrimitive?.content == level.name) &&
                    (module == null || entry["module"]?.jsonPrimitive?.content == module.name) &&
                    (query.isBlank() || entry.toString().contains(query, ignoreCase = true)) && seen++ >= skip
                ) matches.add(entry)
                matches.size <= 100
            }
            if (matches.size > 100) break
        }
        DiagnosticPage(matches.take(100), matches.size > 100)
    }

    fun recentIncidents(): List<JsonObject> = synchronized(lock) {
        flush()
        val latest = mutableMapOf<String, JsonObject>()
        synchronized(crashLock) {
            for (file in crashFiles() + eventFiles()) {
                visitDiagnosticEntries(file) { entry ->
                    val event = entry["event"]?.jsonPrimitive?.content.orEmpty()
                    if (event in setOf("UNCAUGHT_EXCEPTION", "PROCESS_EXIT")) {
                        if ((entry["time"]?.jsonPrimitive?.longOrNull ?: 0) >=
                            (latest[event]?.get("time")?.jsonPrimitive?.longOrNull ?: 0)) latest[event] = entry
                    }
                    true
                }
            }
        }
        latest.values.sortedByDescending { it["time"]?.jsonPrimitive?.longOrNull ?: 0 }
    }

    fun latestIncident(): JsonObject? = recentIncidents().firstOrNull()

    /** Holds the writer only while making a bounded snapshot, never while writing to a document provider. */
    fun export(output: OutputStream, metadata: JsonObject, temporaryDirectory: File) {
        check(temporaryDirectory.isDirectory || temporaryDirectory.mkdirs())
        val snapshot = File(temporaryDirectory, UUID.randomUUID().toString())
        check(snapshot.mkdir())
        try {
            synchronized(lock) {
                flush()
                check(!storageFailed) { "Diagnostic storage unavailable" }
                synchronized(crashLock) {
                    (eventFiles() + crashFiles()).forEach { it.copyTo(File(snapshot, it.name)) }
                }
                File(snapshot, "metadata.json").writeText(buildJsonObject {
                    metadata.forEach { (key, value) -> put(key, value) }
                    put("schema", 1)
                    put("enabled", enabled)
                    put("detailed", monotonicMillis() < detailedUntil)
                    put("dropped", dropped.get())
                }.toString())
            }
            ZipOutputStream(output).use { zip ->
                snapshot.listFiles().orEmpty().sortedBy { it.name }.forEach { file ->
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        } finally { snapshot.deleteRecursively() }
    }

    private fun publishState() {
        _state.value = DiagnosticState(
            enabled, if (enabled) ((detailedUntil - monotonicMillis()).coerceAtLeast(0) + 999) / 1000 else 0,
            (eventFiles() + crashFiles()).sumOf { it.length() }, dropped.get(), storageFailed,
        )
    }

    override fun close() {
        executor?.shutdown()
        flush()
    }

    companion object { const val RETENTION_MS = 7 * 24 * 60 * 60_000L }
}

internal class DiagnosticCrashHandler(
    private val capture: (Throwable) -> Unit,
    private val previous: Thread.UncaughtExceptionHandler,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        try { capture(error) } catch (_: Throwable) { }
        finally { previous.uncaughtException(thread, error) }
    }
}
