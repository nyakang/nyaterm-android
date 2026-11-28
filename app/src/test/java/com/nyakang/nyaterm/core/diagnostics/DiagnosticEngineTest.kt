package com.nyakang.nyaterm.core.diagnostics

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiagnosticEngineTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun directory() = temporary.newFolder()
    private fun DiagnosticEngine.event(
        event: DiagnosticEvent = DiagnosticEvent.APP_STARTED,
        operation: String? = null,
        error: Throwable? = null,
    ) = record(event, operation, error, emptyMap())
    private fun DiagnosticEngine.entries() = readPage(null, null, "", 0).entries

    @Test fun privateTextNeverReachesFilesLogcatOrExport() {
        val dir = directory()
        val logcat = mutableListOf<String>()
        val secrets = listOf("p@ss-word-unique", "-----BEGIN PRIVATE KEY-----", "Bearer sk-secret",
            "root@192.0.2.20", "/home/secret/file", "terminal-output-marker", "AI-body-marker", "otp-123456")
        val error = IOException(secrets.joinToString(" "), IllegalStateException(secrets.reversed().joinToString(" ")))
        DiagnosticEngine(dir, logcat = { _, line -> logcat.add(line) }, startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.CONNECT_FAILED, secrets.joinToString(), error)
            engine.event(DiagnosticEvent.REQUEST_FAILED, "request", error)
            engine.event(DiagnosticEvent.EMULATOR_ERROR, "session", error)
            engine.captureCrash(error)
            engine.flush()
            val archive = ByteArrayOutputStream()
            engine.export(archive, buildJsonObject { put("app_version", "test") }, directory())
            val content = zipContents(archive.toByteArray()).values.joinToString() +
                dir.listFiles()!!.joinToString { it.readText() } + logcat.joinToString()
            secrets.forEach { assertFalse("Leaked $it", content.contains(it)) }
            assertTrue(content.contains("java.io.IOException"))
            assertTrue(content.contains("privateTextNeverReachesFilesLogcatOrExport"))
            assertTrue(content.contains("java.lang.IllegalStateException"))
        }
    }

    @Test fun retainedCrashesKeepOriginalBuildAfterAnUpgrade() {
        val dir = directory()
        DiagnosticEngine(dir, build = buildJsonObject { put("version_code", 1) }, startWorker = false).use {
            it.captureCrash(IOException())
        }
        DiagnosticEngine(dir, build = buildJsonObject { put("version_code", 2) }, startWorker = false).use {
            it.event()
            assertEquals(1, it.latestIncident()!!["build"]!!.jsonObject["version_code"]!!.jsonPrimitive.int)
            assertEquals(2, it.entries().single()["build"]!!.jsonObject["version_code"]!!.jsonPrimitive.int)
        }
    }

    @Test fun debugExpiresAndDoesNotSurviveRestart() {
        var now = 0L
        val dir = directory()
        DiagnosticEngine(dir, monotonicMillis = { now }, startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.PROBE_FAILED)
            assertTrue(engine.entries().isEmpty())
            engine.setDetailed(true)
            engine.event(DiagnosticEvent.PROBE_FAILED)
            now = 30 * 60_000L
            engine.event(DiagnosticEvent.PROBE_FAILED)
            assertEquals(1, engine.entries().size)
            assertEquals(0, engine.state.value.detailedSeconds)
        }
        DiagnosticEngine(dir, monotonicMillis = { 0 }, startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.PROBE_FAILED)
            assertEquals(1, engine.entries().size)
        }
    }

    @Test fun disableDiscardsPendingAndPreventsCrashAndLogcat() {
        var persisted = true
        var watermark = 0L
        val logcat = mutableListOf<String>()
        DiagnosticEngine(directory(), persistEnabled = { persisted = it }, advanceExitWatermark = { watermark = it },
            logcat = { _, line -> logcat.add(line) }, startWorker = false).use { engine ->
            engine.event()
            engine.setEnabled(false)
            engine.event(DiagnosticEvent.CONNECT_FAILED)
            engine.captureCrash(IOException("secret"))
            engine.flush()
            assertTrue(engine.entries().isEmpty())
            assertTrue(logcat.isEmpty())
            assertFalse(persisted)
            assertTrue(watermark > 0)
            engine.setEnabled(true)
            engine.event()
            assertEquals(1, engine.entries().size)
        }
    }

    @Test fun overflowIsCountedAndReportedWithoutBlockingProducer() {
        DiagnosticEngine(directory(), queueCapacity = 2, startWorker = false).use { engine ->
            repeat(5) { engine.event() }
            engine.flush()
            assertEquals(3, engine.state.value.dropped)
            val dropped = engine.entries().single { it["event"]!!.jsonPrimitive.content == "EVENTS_DROPPED" }
            assertEquals(3, dropped["fields"]!!.jsonObject["COUNT"]!!.jsonPrimitive.long)
            engine.flush()
            assertEquals(3, engine.entries().size)
        }
    }

    @Test fun rotationAndExpiryBoundStorage() {
        var now = System.currentTimeMillis()
        val dir = directory()
        DiagnosticEngine(dir, fileLimit = 800, wallTime = { now }, startWorker = false).use { engine ->
            repeat(100) { engine.event(); engine.flush(); now++ }
            val files = dir.listFiles()!!
            assertEquals(5, files.size)
            assertTrue(files.all { it.length() <= 800 })
            now += DiagnosticEngine.RETENTION_MS + 1
            engine.flush()
            assertEquals(0, dir.listFiles()!!.size)
        }
    }

    @Test fun newWritesDoNotExtendRetentionOfOlderRecords() {
        var now = System.currentTimeMillis()
        val dir = directory()
        DiagnosticEngine(dir, wallTime = { now }, startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.APP_STARTED)
            engine.flush()
            now += DiagnosticEngine.RETENTION_MS - 1
            engine.event(DiagnosticEvent.AUTHENTICATED)
            engine.flush()
            now += 2
            engine.flush()
            assertTrue(engine.entries().isEmpty())
        }
    }

    @Test fun crashesAreBoundedAndCauseCyclesAreSafe() {
        var now = System.currentTimeMillis()
        val dir = directory()
        val first = IOException("secret")
        val second = IOException("private", first)
        first.initCause(second)
        first.stackTrace = Array(500) { StackTraceElement("x".repeat(200), "y".repeat(200), "private-file", 1) }
        DiagnosticEngine(dir, wallTime = { now }, startWorker = false).use { engine ->
            repeat(7) { engine.captureCrash(first); now++ }
            assertEquals(3, dir.listFiles()!!.size)
            dir.listFiles()!!.forEach {
                assertTrue(it.length() <= 16 * 1024 + 1)
                Json.parseToJsonElement(it.readText())
                assertFalse(it.readText().contains("private-file"))
            }
            assertNotNull(engine.latestIncident())
        }
    }

    @Test fun originalCrashHandlerAlwaysRunsEvenIfCaptureFails() {
        val error = OutOfMemoryError()
        var observed: Throwable? = null
        val handler = DiagnosticCrashHandler({ throw IOException() }, { _, caught -> observed = caught })
        handler.uncaughtException(Thread.currentThread(), error)
        assertSame(error, observed)
    }

    @Test fun clearDropsQueuedDataAndAdvancesExitWatermark() {
        var watermark = 0L
        DiagnosticEngine(directory(), wallTime = { 200 }, advanceExitWatermark = { watermark = it }, startWorker = false).use { engine ->
            engine.event()
            engine.captureCrash(IOException())
            engine.clear()
            engine.importExit(150, emptyMap()) { watermark }
            assertTrue(engine.entries().isEmpty())
            engine.importExit(300, emptyMap()) { watermark }
            engine.importExit(300, emptyMap()) { watermark }
            assertEquals(1, engine.entries().size)
            assertEquals(300, watermark)
        }
    }

    @Test fun corruptTailDoesNotDestroyNextEvent() {
        val dir = directory()
        DiagnosticEngine(dir, startWorker = false).use { engine ->
            engine.event()
            engine.flush()
            File(dir, "events-0.jsonl").appendText("{\"truncated\":")
            engine.event(DiagnosticEvent.AUTHENTICATED)
            assertEquals(2, engine.entries().size)
        }
    }

    @Test fun concurrentWritersProduceValidDistinctEvents() {
        DiagnosticEngine(directory(), startWorker = false).use { engine ->
            val threads = List(8) { index -> Thread { repeat(40) { engine.event(operation = "$index:$it") } } }
            threads.forEach(Thread::start)
            threads.forEach(Thread::join)
            engine.flush()
            val entries = (0..3).flatMap { engine.readPage(null, null, "", it).entries }
            assertEquals(320, entries.size)
            assertEquals(320, entries.map { it["operation"] }.toSet().size)
            assertEquals(0, engine.state.value.dropped)
        }
    }

    @Test fun clearInvalidatesProducerAlreadyBuildingRecord() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val error = object : Exception() {
            override val cause: Throwable? get() {
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return null
            }
        }
        DiagnosticEngine(directory(), startWorker = false).use { engine ->
            val producer = Thread { engine.event(error = error) }
            producer.start()
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            engine.clear()
            release.countDown()
            producer.join(5_000)
            assertFalse(producer.isAlive)
            assertTrue(engine.entries().isEmpty())
        }
    }

    @Test fun diskFailureDoesNotEscapeAndRecovers() {
        val parent = directory()
        val dir = File(parent, "logs").apply { writeText("not a directory") }
        DiagnosticEngine(dir, startWorker = false).use { engine ->
            engine.event()
            engine.flush()
            assertTrue(engine.state.value.storageFailed)
            assertTrue(dir.delete())
            assertEquals(1, engine.entries().size)
            assertFalse(engine.state.value.storageFailed)
        }
    }

    @Test fun exportSnapshotSurvivesClearAndCleansUpAfterOutputFailure() {
        val temp = directory()
        DiagnosticEngine(directory(), startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.CONNECT_FAILED)
            val didClear = AtomicBoolean()
            val output = object : ByteArrayOutputStream() {
                override fun write(bytes: ByteArray, off: Int, len: Int) {
                    if (didClear.compareAndSet(false, true)) engine.clear()
                    super.write(bytes, off, len)
                }
            }
            engine.export(output, buildJsonObject {}, temp)
            assertTrue(zipContents(output.toByteArray()).values.any { it.contains("CONNECT_FAILED") })
            assertTrue(engine.entries().isEmpty())
            assertEquals(0, temp.listFiles()!!.size)
            try {
                engine.export(object : java.io.OutputStream() { override fun write(b: Int) { throw IOException() } }, buildJsonObject {}, temp)
                fail("Expected output failure")
            } catch (_: IOException) { }
            assertEquals(0, temp.listFiles()!!.size)
        }
    }

    @Test fun malformedAndOversizedRecordsAreSkippedAndNewestIsFirst() {
        val dir = directory()
        DiagnosticEngine(dir, startWorker = false).use { engine ->
            engine.event(DiagnosticEvent.APP_STARTED)
            engine.flush()
            File(dir, "events-0.jsonl").appendText("{\"level\":{}}\n" + "x".repeat(20 * 1024) + "\n")
            engine.event(DiagnosticEvent.AUTHENTICATED)
            val records = engine.entries()
            assertEquals(2, records.size)
            assertEquals("AUTHENTICATED", records.first()["event"]!!.jsonPrimitive.content)
        }
    }

    @Test fun failedAppendCountsLostEventsAndRecoveryReportsThem() {
        val dir = directory()
        val blocked = File(dir, "events-0.jsonl").apply { mkdir() }
        DiagnosticEngine(dir, startWorker = false).use { engine ->
            engine.event()
            engine.flush()
            assertTrue(engine.state.value.storageFailed)
            assertEquals(1L, engine.state.value.dropped)
            blocked.delete()
            val records = engine.entries()
            assertEquals("EVENTS_DROPPED", records.single()["event"]!!.jsonPrimitive.content)
            assertFalse(engine.state.value.storageFailed)
        }
    }

    @Test fun filteringPaginatesWithoutIncludingOtherModules() {
        DiagnosticEngine(directory(), startWorker = false).use { engine ->
            repeat(205) { engine.event(DiagnosticEvent.CONNECT_FAILED, "ssh-$it") }
            repeat(20) { engine.event(DiagnosticEvent.REQUEST_FAILED, "ai-$it") }
            val first = engine.readPage(DiagnosticLevel.ERROR, DiagnosticModule.SSH, "CONNECT", 0)
            assertEquals(100, first.entries.size)
            assertTrue(first.hasMore)
            val last = engine.readPage(DiagnosticLevel.ERROR, DiagnosticModule.SSH, "CONNECT", 2)
            assertEquals(5, last.entries.size)
            assertFalse(last.hasMore)
        }
    }

    private fun zipContents(bytes: ByteArray): Map<String, String> = buildMap {
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                put(entry.name, zip.readBytes().toString(Charsets.UTF_8))
            }
        }
    }
}
