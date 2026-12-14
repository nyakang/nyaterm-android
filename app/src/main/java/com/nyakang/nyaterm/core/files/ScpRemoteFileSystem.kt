package com.nyakang.nyaterm.core.files

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Session
import com.nyakang.nyaterm.core.ssh.SshConnectionFactory
import java.io.*
import java.util.UUID
import kotlinx.coroutines.*

internal fun RemotePath.shellPath(): String {
    require(value.startsWith("/") && '\u0000' !in value)
    return "'" + value.replace("'", "'\\''") + "'"
}

internal class ScpRemoteFileSystem(private val session: Session) : RemoteFileSystem {
    override val isConnected get() = session.isConnected
    override suspend fun refreshConnectionState() = isConnected
    override fun close() = session.disconnect()
    private var scp = false

    suspend fun probe() {
        scp = command("stat -c %f / >/dev/null || exit 1; if command -v scp >/dev/null; then printf yes; fi") == "yes"
    }

    private suspend fun <T> exec(script: String, block: (InputStream, OutputStream) -> T): T =
        withContext(Dispatchers.IO) {
            val channel = session.openChannel("exec") as ChannelExec
            AutoCloseable { channel.disconnect() }.useForTransfer {
                val errors = ByteArrayOutputStream()
                channel.setErrStream(object : OutputStream() {
                    override fun write(b: Int) { if (errors.size() < 4096) errors.write(b) }
                })
                channel.setCommand("LC_ALL=C; export LC_ALL; $script")
                val input = channel.inputStream
                val output = channel.outputStream
                runInterruptible { channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS) }
                val result = runInterruptible { block(input, output) }
                withTimeout(15000) { while (!channel.isClosed) delay(20) }
                check(channel.exitStatus == 0) { errors.toString("UTF-8").ifBlank { "SSH exec: ${channel.exitStatus}" } }
                result
            }
        }

    private suspend fun command(script: String) = exec(script) { input, output ->
        output.close()
        val bytes = ByteArrayOutputStream()
        copy(input, bytes, null) { require(it <= 16L * 1024 * 1024) }
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
    }

    override suspend fun home() = RemotePath(command("pwd -P").removeSuffix("\n"))
    override suspend fun resolve(path: RemotePath) = RemotePath(command("readlink -f ${path.shellPath()}").removeSuffix("\n"))

    private fun attributes(path: RemotePath, line: String): RemoteFileAttributes {
        val fields = line.trim().split(' ')
        val mode = fields[0].toInt(16)
        return RemoteFileAttributes(path, mode and 0xf000 == 0x4000, mode and 0xf000 == 0xa000,
            fields[1].toLong(), fields[2].toLong(), mode, fields[3].toInt(), fields[4].toInt())
    }

    override suspend fun stat(path: RemotePath) = attributes(path, command("$STAT ${path.shellPath()}"))

    override suspend fun list(path: RemotePath): List<RemoteFileEntry> {
        val data = command("""
            cd ${path.shellPath()} || exit 1
            [ -r . ] && [ -x . ] || exit 1
            for f in ./* ./.[!.]* ./..?*; do
                [ -e "${'$'}f" ] || [ -L "${'$'}f" ] || continue
                printf '%s\000' "${'$'}f"
                $STAT "${'$'}f" || exit 1
            done
        """.trimIndent())
        val entries = mutableListOf<RemoteFileEntry>()
        var start = 0
        while (start < data.length) {
            val end = data.indexOf('\u0000', start)
            val name = data.substring(start, end).removePrefix("./")
            require(name !in listOf(".", "..") && '/' !in name)
            start = data.indexOf('\n', end) + 1
            require(start > end)
            val attr = attributes(path.child(name), data.substring(end + 1, start))
            entries += RemoteFileEntry(name, attr.path, attr.isDirectory, attr.isSymbolicLink,
                attr.sizeBytes, attr.modifiedTimeSeconds, attr.permissions)
        }
        return entries.sortedWith(compareByDescending<RemoteFileEntry> { it.isDirectory }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    override suspend fun createFile(path: RemotePath) { command("set -C; : > ${path.shellPath()}") }
    override suspend fun createDirectory(path: RemotePath) { command("mkdir ${path.shellPath()}") }
    override suspend fun rename(from: RemotePath, to: RemotePath) {
        val dest = to.shellPath()
        command("[ ! -e $dest ] && [ ! -L $dest ] && mv ${from.shellPath()} $dest")
    }

    override suspend fun delete(path: RemotePath) {
        val op = if (stat(path).isDirectory) "rmdir" else "rm"
        command("$op ${path.shellPath()}")
    }

    override suspend fun chmod(path: RemotePath, mode: Int) {
        require(mode in 0..0xfff)
        val p = path.shellPath()
        command("[ ! -L $p ] && chmod ${mode.toString(8)} $p")
    }

    private fun copy(input: InputStream, output: OutputStream, size: Long?, progress: (Long) -> Unit) {
        val buffer = ByteArray(32768)
        var done = 0L
        progress(done)
        while (size == null || done < size) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), size?.minus(done) ?: Long.MAX_VALUE).toInt())
            if (count < 0) break
            output.write(buffer, 0, count)
            done += count
            progress(done)
        }
        if (size != null && done != size) throw EOFException()
        output.flush()
    }

    private fun InputStream.line(): String = buildString {
        while (length < 8192) {
            val byte = read()
            if (byte == -1) throw EOFException()
            if (byte == 10) return@buildString
            append(byte.toChar())
        }
        error("Invalid SCP header")
    }

    private fun InputStream.ack() {
        val code = read()
        check(code == 0) { if (code < 0) "SCP disconnected" else line() }
    }

    private fun OutputStream.ack() { write(0); flush() }

    override suspend fun download(source: RemotePath, destination: OutputStream, totalBytes: Long?, onProgress: (Long) -> Unit) {
        val path = source.shellPath()
        if (!scp || '\n' in source.name || '\r' in source.name) {
            exec("cat $path") { input, out -> out.close(); copy(input, destination, null, onProgress) }
            return
        }
        exec("scp -f $path") { input, out ->
            out.ack()
            val header = input.line().split(' ', limit = 3)
            require(header.size == 3 && header[0].matches(Regex("C[0-7]{4}")))
            val size = header[1].toLong()
            require(size >= 0)
            out.ack()
            copy(input, destination, size, onProgress)
            input.ack()
            out.ack()
            out.close()
        }
    }

    private suspend fun stage(source: InputStream, target: RemotePath, size: Long?, progress: (Long) -> Unit,
        publish: suspend (RemotePath) -> Unit) {
        val tmp = requireNotNull(target.parentOrNull()).child(".nyaterm-${UUID.randomUUID()}.part")
        val p = tmp.shellPath()
        try {
            if (scp && size != null && size >= 0) {
                exec("umask 077; scp -t $p") { input, out ->
                    input.ack()
                    out.write("C0600 $size data\n".encodeToByteArray())
                    out.flush()
                    input.ack()
                    copy(source, out, size, progress)
                    require(source.read() == -1)
                    out.ack()
                    input.ack()
                    out.close()
                }
            } else exec("umask 077; set -C; cat > $p") { _, out -> copy(source, out, null, progress); out.close() }
            publish(tmp)
        } finally {
            withContext(NonCancellable) { runCatching { command("rm -f $p") } }
        }
    }

    override suspend fun upload(source: InputStream, destination: RemotePath, totalBytes: Long?, onProgress: (Long) -> Unit) {
        stage(source, destination, totalBytes, onProgress) {
            command("ln -T ${it.shellPath()} ${destination.shellPath()}")
        }
    }

    override suspend fun readEditorSnapshot(path: RemotePath): EditorSnapshot {
        val before = stat(path)
        require(before.permissions and 0xf000 == 0x8000 && before.sizeBytes <= EDITOR_MAX_BYTES)
        val sink = EditorByteSink()
        download(path, sink, before.sizeBytes) {}
        require(before == stat(path) && sink.size().toLong() == before.sizeBytes)
        val bytes = sink.toByteArray()
        return EditorSnapshot(bytes, EditorBaseline.from(bytes, before))
    }

    override suspend fun saveEditorSnapshot(path: RemotePath, bytes: ByteArray, expected: EditorBaseline,
        allowDirectOverwrite: Boolean): EditorSaveResult {
        require(bytes.size <= EDITOR_MAX_BYTES)
        var committing = false
        return try {
            var conflict: EditorSnapshot? = null
            stage(bytes.inputStream(), path, bytes.size.toLong(), {}) { tmp ->
                val current = readEditorSnapshot(path)
                if (current.baseline != expected) conflict = current
                else {
                    val attr = stat(tmp)
                    require(attr.uid == expected.uid && attr.gid == expected.gid)
                    chmod(tmp, expected.permissions and 0xfff)
                    committing = true
                    command("mv -f ${tmp.shellPath()} ${path.shellPath()}")
                }
            }
            conflict?.let { EditorSaveResult.Conflict(it) } ?: EditorSaveResult.Saved(readEditorSnapshot(path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (committing) EditorSaveResult.Uncertain(e) else EditorSaveResult.Failed(e)
        }
    }

    private companion object { const val STAT = "stat -c '%f %s %Y %u %g'" }
}
