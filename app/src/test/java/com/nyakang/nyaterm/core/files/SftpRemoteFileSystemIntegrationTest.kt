package com.nyakang.nyaterm.core.files

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Before
import org.junit.Test

/** Run against an isolated local OpenSSH server; see docs/file-transfer-reliability-plan.md. */
class SftpRemoteFileSystemIntegrationTest {
    private var fs: SftpRemoteFileSystem? = null
    private var controlChannel: ChannelSftp? = null
    private var directory: java.io.File? = null

    @Before
    fun connect() = runBlocking {
        val port = System.getenv("NYATERM_SFTP_TEST_PORT")
        val identity = System.getenv("NYATERM_SFTP_TEST_IDENTITY")
        assumeNotNull(port, identity)
        val jsch = JSch().apply { addIdentity(identity) }
        val session = jsch.getSession(System.getProperty("user.name"), "127.0.0.1", port!!.toInt())
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(5000)
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(5000)
        controlChannel = channel
        fs = SftpRemoteFileSystem(session, channel)
        directory = Files.createTempDirectory("nyaterm-sftp-test-").toFile()
    }

    @Test
    fun recursiveModes_skipLinksAndPreserveTargets() = runBlocking {
        val remote = fs!!
        val root = directory!!
        val nested = java.io.File(root, "nested").apply { mkdir() }
        val file = java.io.File(nested, "test").apply { writeText("hello") }
        val link = java.io.File(nested, "link")
        Files.createSymbolicLink(link.toPath(), file.toPath())
        val target = RemotePath(file.absolutePath)
        assertEquals(target, remote.resolve(RemotePath(link.absolutePath)))
        val path = RemotePath(nested.absolutePath)
        var progress = ModeProgress()
        remote.changeModes(remote.stat(path), 493, 384) { progress = it }
        assertEquals(ModeProgress(changed = 2, skipped = 1), progress)
        assertEquals(384, remote.stat(target).permissions and 511)
        assertEquals(493, remote.stat(path).permissions and 511)
    }

    @After
    fun close() {
        fs?.close()
        directory?.deleteRecursively()
    }

    @Test
    fun specialNamesRoundTripWithoutChangingAdjacentFiles() = runBlocking {
        val remote = fs!!
        val root = RemotePath(directory!!.absolutePath)
        val nested = root.child("目录 *?\\")
        remote.createDirectory(nested)
        val target = nested.child("report*?\\.txt")
        val adjacent = nested.child("report123.txt")
        remote.upload("adjacent".byteInputStream(), adjacent, 8) {}
        remote.upload("contents".byteInputStream(), target, 8) {}
        val output = ByteArrayOutputStream()
        remote.download(target, output, 8) {}
        assertEquals("contents", output.toString("UTF-8"))
        assertEquals(setOf(target.name, adjacent.name), remote.list(nested).map { it.name }.toSet())
        remote.rename(target, nested.child("renamed*?\\"))
        remote.delete(nested.child("renamed*?\\"))
        assertEquals(listOf(adjacent.name), remote.list(nested).map { it.name })
    }

    @Test
    fun concurrentSameNameUploadsPublishExactlyOneCompleteFile() = runBlocking {
        val remote = fs!!
        val destination = RemotePath(directory!!.absolutePath).child("same-name")
        val reading = CountDownLatch(2)
        fun input(value: Byte): InputStream = object : ByteArrayInputStream(ByteArray(64 * 1024) { value }) {
            private val waited = AtomicBoolean()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (waited.compareAndSet(false, true)) {
                    reading.countDown()
                    check(reading.await(5, TimeUnit.SECONDS))
                }
                return super.read(buffer, offset, length)
            }
        }
        val first = async(Dispatchers.IO) { runCatching { remote.upload(input(1), destination, 65536) {} } }
        val second = async(Dispatchers.IO) { runCatching { remote.upload(input(2), destination, 65536) {} } }
        val results = listOf(first.await(), second.await())
        assertEquals(1, results.count { it.isSuccess })
        val bytes = directory!!.resolve("same-name").readBytes()
        assertEquals(65536, bytes.size)
        assertTrue(bytes.all { it == 1.toByte() } || bytes.all { it == 2.toByte() })
        assertEquals(listOf("same-name"), directory!!.list()!!.toList())
    }

    @Test
    fun failedUploadNeverPublishesTargetOrDeletesExistingFile() = runBlocking {
        val remote = fs!!
        val root = RemotePath(directory!!.absolutePath)
        val existing = directory!!.resolve("existing").apply { writeText("keep me") }
        assertTrue(runCatching { remote.upload("replace".byteInputStream(), root.child("existing"), 7) {} }.isFailure)
        assertEquals("keep me", existing.readText())
        val broken = object : InputStream() {
            var reads = 0
            override fun read(): Int {
                if (++reads > 10) throw IOException("source failed")
                return 1
            }
        }
        assertTrue(runCatching { remote.upload(broken, root.child("failed"), null) {} }.isFailure)
        assertEquals(listOf("existing"), directory!!.list()!!.toList())
    }
    @Test
    fun editorReplacesAtomicallyAndDetectsContentAndAttributeConflicts() = runBlocking {
        val remote = fs!!
        val local = directory!!.resolve("config *?\\.yaml").apply { writeText("name: 原始\r\n") }
        local.setExecutable(true, true)
        val path = RemotePath(local.absolutePath)
        val original = remote.readEditorSnapshot(path)
        val bytes = "name: changed\r\n".toByteArray()
        val saved = remote.saveEditorSnapshot(path, bytes, original.baseline)
        assertTrue(saved is EditorSaveResult.Saved)
        saved as EditorSaveResult.Saved
        assertArrayEquals(bytes, local.readBytes())
        assertEquals(original.baseline.permissions, saved.snapshot.baseline.permissions)
        assertEquals(original.baseline.uid, saved.snapshot.baseline.uid)
        assertEquals(original.baseline.gid, saved.snapshot.baseline.gid)
        // Same-sized contents with preserved mtime still conflict by digest.
        val modified = local.lastModified()
        local.writeBytes(ByteArray(bytes.size) { 65 })
        local.setLastModified(modified)
        assertTrue(remote.saveEditorSnapshot(path, bytes, saved.snapshot.baseline) is EditorSaveResult.Conflict)
        assertTrue(local.readBytes().all { it == 65.toByte() })
        assertEquals(listOf(local.name), directory!!.list()!!.toList())
    }

    @Test
    fun editorRejectsOversizeAndNeverOverwritesSymlinks() = runBlocking {
        val remote = fs!!
        val local = directory!!.resolve("large").apply { writeBytes(ByteArray(EDITOR_MAX_BYTES + 1)) }
        assertTrue(runCatching { remote.readEditorSnapshot(RemotePath(local.absolutePath)) }.isFailure)
        val target = directory!!.resolve("target").apply { writeText("original") }
        val link = directory!!.resolve("link")
        Files.createSymbolicLink(link.toPath(), target.toPath())
        val path = RemotePath(link.absolutePath)
        val snapshot = remote.readEditorSnapshot(path)
        assertTrue(snapshot.baseline.symbolicLink)
        assertTrue(remote.saveEditorSnapshot(path, "new".toByteArray(), snapshot.baseline, true) is EditorSaveResult.Failed)
        assertEquals("original", target.readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun editorRequiresConfirmationForDirectOverwriteAndPreservesMode() = runBlocking {
        // Model a server that does not advertise atomic replacement on this connection.
        val field = ChannelSftp::class.java.getDeclaredField("extensions").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val extensions = field.get(controlChannel) as java.util.Hashtable<String, String>
        extensions.remove("posix-rename@openssh.com")
        val remote = fs!!
        val local = directory!!.resolve("direct.txt").apply { writeText("original content"); setExecutable(true, true) }
        val path = RemotePath(local.absolutePath)
        val original = remote.readEditorSnapshot(path)
        val replacement = "short".toByteArray()
        assertEquals(EditorSaveResult.NeedsDirectOverwrite, remote.saveEditorSnapshot(path, replacement, original.baseline))
        assertEquals("original content", local.readText())
        val saved = remote.saveEditorSnapshot(path, replacement, original.baseline, true) as EditorSaveResult.Saved
        assertArrayEquals(replacement, local.readBytes())
        assertEquals(original.baseline.permissions, saved.snapshot.baseline.permissions)
        assertEquals(listOf("direct.txt"), directory!!.list()!!.toList())
    }

}
