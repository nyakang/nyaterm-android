package com.nyakang.nyaterm.core.files

import com.jcraft.jsch.JSch
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test

class ScpTest {
    @Test fun shellPath_preservesSingleQuotes() {
        assertEquals("'/x'\\''y'", RemotePath("/x'y").shellPath())
        assertFalse(subsystemUnavailable(java.net.SocketTimeoutException()))
    }

    @Test fun roundTripDropbear() = runBlocking {
        val fixture = System.getenv("NYATERM_DROPBEAR_FIXTURE")
        assumeNotNull(fixture)
        fun login() = JSch().apply {
            addIdentity("$fixture/id")
            setKnownHosts("$fixture/hosts")
        }.getSession("root", "127.0.0.1", 42392)
            .apply {
                setConfig("StrictHostKeyChecking", "yes")
                connect(5000)
            }
        val session = login()
        val failure = runCatching { session.openChannel("sftp").connect(5000) }.exceptionOrNull()
        session.disconnect()
        assertTrue(failure.toString(), failure is Exception && subsystemUnavailable(failure))
        ScpRemoteFileSystem(login()).use { fs ->
            fs.probe()
            val dir = fs.home().child(UUID.randomUUID().toString())
            fs.createDirectory(dir)
            val file = dir.child("a ' * ? 文件")
            fs.upload("hello".byteInputStream(), file, 5) {}
            assertEquals(file, fs.list(dir).single().path)
            val snapshot = fs.readEditorSnapshot(file)
            assertEquals("hello", snapshot.bytes.decodeToString())
            assertTrue(fs.saveEditorSnapshot(file, "edited".encodeToByteArray(), snapshot.baseline) is EditorSaveResult.Saved)
            assertEquals("edited", fs.readEditorSnapshot(file).bytes.decodeToString())
            fs.chmod(file, 420)
            assertEquals(420, fs.stat(file).permissions and 511)
            fs.delete(file)
            fs.delete(dir)
        }
    }
}
