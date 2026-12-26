package com.nyakang.nyaterm.core.files

import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteEditorControllerTest {
    private val target = EditorTarget("id", "host", 22, "me", "/a.txt")
    private class FakeFs : RemoteFileSystem {
        var bytes = "original".toByteArray()
        var forced: EditorSaveResult? = null
        var writes = 0
        var uploadFailure: Exception? = null
        var readFailure: Exception? = null
        var afterUpload: () -> Unit = {}
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        fun snapshot() = EditorSnapshot(bytes, EditorBaseline(editorDigest(bytes), bytes.size.toLong(), 1, 33188, 1000, 1000))
        override val isConnected = true
        override suspend fun readEditorSnapshot(path: RemotePath): EditorSnapshot {
            readFailure?.let { throw it }
            return snapshot()
        }
        override suspend fun saveEditorSnapshot(path: RemotePath, bytes: ByteArray, expected: EditorBaseline, allowDirectOverwrite: Boolean): EditorSaveResult {
            gate?.await()
            forced?.let { return it }
            if (expected != snapshot().baseline) return EditorSaveResult.Conflict(snapshot())
            writes++
            this.bytes = bytes
            return EditorSaveResult.Saved(snapshot())
        }
        override suspend fun home() = RemotePath("/")
        override suspend fun list(path: RemotePath) = emptyList<RemoteFileEntry>()
        override suspend fun stat(path: RemotePath) = error("unused")
        override suspend fun createFile(path: RemotePath) = Unit
        override suspend fun createDirectory(path: RemotePath) = Unit
        override suspend fun rename(from: RemotePath, to: RemotePath) = Unit
        override suspend fun delete(path: RemotePath) = Unit
        override suspend fun upload(source: InputStream, destination: RemotePath, totalBytes: Long?, onProgress: (Long) -> Unit) {
            uploadFailure?.let { throw it }
            bytes = source.readBytes()
            afterUpload()
        }
        override suspend fun download(source: RemotePath, destination: OutputStream, totalBytes: Long?, onProgress: (Long) -> Unit) = Unit
        override suspend fun refreshConnectionState() = true
        override fun close() = Unit
    }
    private class Connection(val target: EditorTarget, var fs: RemoteFileSystem) : EditorConnectionAccess {
        var connected = true
        override fun editorConnection(target: EditorTarget): RemoteFileSystem {
            check(connected && target == this.target)
            return fs
        }
        override fun isEditorConnectionCurrent(target: EditorTarget, fs: RemoteFileSystem) = connected && this.target == target && this.fs === fs
        override fun refresh() = Unit
    }

    @Test fun draftsRecoverOfflineAndDiscardDoesNotResurrectOnViewRelease() = runTest {
        val directory = Files.createTempDirectory("controller").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val connection = Connection(target, FakeFs())
        val first = RemoteEditorController(connection, directory, dispatcher, dispatcher)
        var second: RemoteEditorController? = null
        try {
            first.open(target); advanceUntilIdle()
            first.edit("draft 中文", 2, 0, 20); advanceUntilIdle()
            val persisted = first.drafts.value.single()
            first.dispose()
            connection.connected = false
            second = RemoteEditorController(connection, directory, dispatcher, dispatcher)
            advanceUntilIdle()
            second.recoverRoute(persisted.id); advanceUntilIdle()
            assertEquals("draft 中文", second.state.value.document!!.text)
            assertTrue(second.state.value.dirty)
            second.close(false); advanceUntilIdle()
            second.flush(); advanceUntilIdle()
            assertTrue(EditorDraftStore(directory).list().isEmpty())
        } finally { first.dispose(); second?.dispose(); directory.deleteRecursively() }
    }

    @Test fun conflictsRequireExplicitVersionAndSavingFreezesEdits() = runTest {
        val directory = Files.createTempDirectory("controller").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFs()
        val controller = RemoteEditorController(Connection(target, fs), directory, dispatcher, dispatcher)
        try {
            controller.open(target); advanceUntilIdle()
            controller.edit("my edit", 0, 0, 0)
            fs.bytes = "external".toByteArray()
            controller.save(); advanceUntilIdle()
            assertNotNull(controller.state.value.conflict)
            assertEquals(0, fs.writes)
            fs.gate = kotlinx.coroutines.CompletableDeferred()
            controller.save(overwriteConflict = true); runCurrent()
            controller.edit("must not apply", 0, 0, 0)
            assertEquals("my edit", controller.state.value.document!!.text)
            fs.gate!!.complete(Unit); advanceUntilIdle()
            assertEquals("my edit", fs.bytes.toString(Charsets.UTF_8))
            assertFalse(controller.state.value.dirty)
            assertTrue(EditorDraftStore(directory).list().isEmpty())
        } finally { controller.dispose(); directory.deleteRecursively() }
    }

    @Test fun wrongHostAndUncertainWritesKeepDraftWithoutAutomaticRetry() = runTest {
        val directory = Files.createTempDirectory("controller").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFs()
        val connection = Connection(target, fs)
        val controller = RemoteEditorController(connection, directory, dispatcher, dispatcher)
        try {
            controller.open(target); advanceUntilIdle()
            controller.edit("edit", 0, 0, 0)
            connection.connected = false
            controller.save(); advanceUntilIdle()
            assertEquals(0, fs.writes)
            assertTrue(controller.state.value.dirty)
            assertEquals("edit", EditorDraftStore(directory).list().single().text)
            connection.connected = true
            fs.forced = EditorSaveResult.Uncertain(java.io.IOException("connection lost"))
            controller.save(); advanceUntilIdle()
            assertTrue(controller.state.value.document!!.uncertain)
            assertTrue(EditorDraftStore(directory).list().single().uncertain)
            // A later manual save verifies a previously successful commit instead of writing again.
            fs.bytes = "edit".toByteArray()
            fs.forced = null
            controller.save(); advanceUntilIdle()
            assertEquals(0, fs.writes)
            assertFalse(controller.state.value.dirty)
        } finally { controller.dispose(); directory.deleteRecursively() }
    }

    @Test fun saveAsFailuresKeepOriginalTargetAndDraft() = runTest {
        for (failure in listOf("exists", "upload", "read", "verify", "connection", "success")) {
            val directory = Files.createTempDirectory("save-as").toFile()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val fs = FakeFs()
            val connection = Connection(target, fs)
            val controller = RemoteEditorController(connection, directory, dispatcher, dispatcher)
            try {
                controller.open(target); advanceUntilIdle()
                controller.edit("latest", 0, 0, 0)
                when (failure) {
                    "exists" -> fs.uploadFailure = IllegalArgumentException("Already exists")
                    "upload" -> fs.uploadFailure = java.io.IOException("Upload failed")
                    "read" -> fs.afterUpload = { fs.readFailure = java.io.IOException("Read failed") }
                    "verify" -> fs.afterUpload = { fs.bytes = "unexpected".toByteArray() }
                    "connection" -> fs.afterUpload = { connection.connected = false }
                }
                controller.save(newName = "new.txt"); advanceUntilIdle()
                if (failure == "success") {
                    assertEquals("/new.txt", controller.state.value.target!!.path)
                    assertFalse(controller.state.value.dirty)
                    assertTrue(EditorDraftStore(directory).list().isEmpty())
                } else {
                    assertEquals(target, controller.state.value.target)
                    assertEquals(target, controller.state.value.document!!.target)
                    val draft = EditorDraftStore(directory).list().single()
                    assertEquals(target, draft.target)
                    assertEquals("latest", draft.text)
                    assertFalse(draft.uncertain)
                    assertTrue(controller.state.value.dirty)
                    assertNotNull(controller.state.value.error)
                }
            } finally { controller.dispose(); directory.deleteRecursively() }
        }
    }

    @Test fun sanitizedDocumentsAreReadOnlyUntilSaveAs() = runTest {
        val directory = Files.createTempDirectory("sanitized-editor").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFs().also {
            it.bytes = "before \u001b[31mred\u001b[0m".toByteArray()
        }
        val controller = RemoteEditorController(Connection(target, fs), directory, dispatcher, dispatcher)
        try {
            controller.open(target); advanceUntilIdle()
            assertTrue(controller.state.value.document!!.sanitizedReadOnly)
            assertEquals("before red", controller.state.value.document!!.text)
            controller.edit("must stay unchanged", 0, 0, 0)
            assertEquals("before red", controller.state.value.document!!.text)
            controller.save(); advanceUntilIdle()
            assertEquals(0, fs.writes)
            assertTrue(controller.state.value.document!!.sanitizedReadOnly)

            controller.save(newName = "cleaned.log"); advanceUntilIdle()
            assertEquals("/cleaned.log", controller.state.value.target!!.path)
            assertFalse(controller.state.value.document!!.sanitizedReadOnly)
            assertFalse(controller.state.value.dirty)
            assertEquals("before red", fs.bytes.toString(Charsets.UTF_8))
        } finally {
            controller.dispose()
            directory.deleteRecursively()
        }
    }

    @Test fun rapidEditsTakeOneSnapshotAndSaveCapturesLastKeystroke() = runTest {
        val directory = Files.createTempDirectory("snapshots").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFs()
        val controller = RemoteEditorController(Connection(target, fs), directory, dispatcher, dispatcher)
        val owner = Any()
        var text = ""
        var snapshots = 0
        try {
            controller.open(target); advanceUntilIdle()
            controller.attachSnapshot(controller.state.value.id, owner) {
                snapshots++
                EditorContentSnapshot(text, text.length, 0, 0)
            }
            repeat(100) { text += "x"; controller.contentChanged(owner) }
            assertEquals(0, snapshots)
            assertTrue(controller.state.value.dirty)
            advanceTimeBy(151); runCurrent()
            assertEquals(1, snapshots)
            text += "last"
            controller.contentChanged(owner)
            controller.save(); advanceUntilIdle()
            assertEquals(2, snapshots)
            assertEquals(text, fs.bytes.toString(Charsets.UTF_8))
            assertFalse(controller.state.value.dirty)
        } finally { controller.dispose(); directory.deleteRecursively() }
    }

    @Test fun releaseCapturesPendingEditAndSnapshotFailureBlocksSave() = runTest {
        val directory = Files.createTempDirectory("snapshots").toFile()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fs = FakeFs()
        val controller = RemoteEditorController(Connection(target, fs), directory, dispatcher, dispatcher)
        val owner = Any()
        var failCapture = true
        try {
            controller.open(target); advanceUntilIdle()
            controller.attachSnapshot(controller.state.value.id, owner) {
                check(!failCapture)
                EditorContentSnapshot("last edit", 9, 1, 2)
            }
            controller.contentChanged(owner)
            controller.save(); runCurrent()
            assertEquals(0, fs.writes)
            assertTrue(controller.state.value.dirty)
            assertNotNull(controller.state.value.error)
            controller.reload(); advanceUntilIdle()
            assertFalse(controller.state.value.dirty)
            assertEquals("original", controller.state.value.document!!.text)
            controller.contentChanged(owner)
            failCapture = false
            controller.detachSnapshot(owner)
            controller.flush(); advanceUntilIdle()
            val draft = EditorDraftStore(directory).list().single()
            assertEquals("last edit", draft.text)
            assertEquals(9, draft.selection)
            assertEquals(controller.state.value.editVersion, controller.state.value.persistedVersion)
            controller.close(false); advanceUntilIdle()
            controller.restore(EditorDraftSummary(draft.id, target)); advanceUntilIdle()
            assertNull(controller.state.value.document)
        } finally { controller.dispose(); directory.deleteRecursively() }
    }

    @Test fun queuedFlushCannotPublishAnOlderEdit() = runTest {
        val directory = Files.createTempDirectory("draft-order").toFile()
        val controller = RemoteEditorController(Connection(target, FakeFs()), directory,
            UnconfinedTestDispatcher(testScheduler), StandardTestDispatcher(testScheduler))
        try {
            controller.open(target); advanceUntilIdle()
            controller.edit("old", 0, 0, 0)
            controller.flush()
            controller.edit("new", 0, 0, 0)
            runCurrent()
            assertTrue(EditorDraftStore(directory).list().isEmpty())
            advanceUntilIdle()
            assertEquals("new", EditorDraftStore(directory).list().single().text)
        } finally { controller.dispose(); directory.deleteRecursively() }
    }
}
