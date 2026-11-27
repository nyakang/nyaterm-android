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
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        fun snapshot() = EditorSnapshot(bytes, EditorBaseline(editorDigest(bytes), bytes.size.toLong(), 1, 33188, 1000, 1000))
        override val isConnected = true
        override suspend fun readEditorSnapshot(path: RemotePath) = snapshot()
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
        override suspend fun upload(source: InputStream, destination: RemotePath, totalBytes: Long?, onProgress: (Long) -> Unit) = Unit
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
}
