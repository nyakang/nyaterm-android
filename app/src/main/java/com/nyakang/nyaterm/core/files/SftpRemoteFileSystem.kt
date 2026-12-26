package com.nyakang.nyaterm.core.files

import com.nyakang.nyaterm.core.diagnostics.*

import android.content.Context
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpProgressMonitor
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.ssh.SshConnectionFactory
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class SftpRemoteFileSystem internal constructor(
    private val session: Session,
    private val channel: ChannelSftp,
) : RemoteFileSystem {
    override val isConnected: Boolean
        get() = session.isConnected && channel.isConnected

    private val operationMutex = Mutex()

    override suspend fun home(): RemotePath = ioOperation {
        RemotePath(channel.home)
    }

    override suspend fun list(path: RemotePath): List<RemoteFileEntry> = ioOperation {
        @Suppress("UNCHECKED_CAST")
        val entries = channel.ls(path.sftpLiteral()) as java.util.Vector<ChannelSftp.LsEntry>
        entries.asSequence()
            .filterNot { it.filename == "." || it.filename == ".." }
            .map { entry ->
                val entryPath = path.child(entry.filename)
                val linkTargetIsDirectory = if (entry.attrs.isLink) {
                    runCatching { channel.stat(entryPath.sftpLiteral()).isDir }.getOrNull()
                } else {
                    null
                }
                RemoteFileEntry(
                    name = entry.filename,
                    path = entryPath,
                    isDirectory = entry.attrs.isDir || linkTargetIsDirectory == true,
                    isSymbolicLink = entry.attrs.isLink,
                    sizeBytes = entry.attrs.size,
                    modifiedTimeSeconds = entry.attrs.mTime.toLong(),
                    permissions = entry.attrs.permissions,
                    linkTargetIsDirectory = linkTargetIsDirectory,
                )
            }
            .sortedWith(
                compareByDescending<RemoteFileEntry> { it.isDirectory }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            .toList()
    }

    override suspend fun stat(path: RemotePath): RemoteFileAttributes = ioOperation {
        channel.lstat(path.sftpLiteral()).toRemoteAttributes(path)
    }

    override suspend fun resolve(path: RemotePath) = ioOperation { RemotePath(channel.realpath(path.value)) }

    override suspend fun chmod(path: RemotePath, mode: Int): Unit = ioOperation {
        require(mode in 0..0xfff && !channel.lstat(path.sftpLiteral()).isLink)
        channel.chmod(mode, path.sftpLiteral())
    }

    override suspend fun createFile(path: RemotePath): Unit = ioOperation {
        channel.requireMissing(path)
        channel.put(path.sftpLiteral()).use { }
    }

    override suspend fun createDirectory(path: RemotePath): Unit = ioOperation {
        channel.requireMissing(path)
        channel.mkdir(path.value)
    }

    override suspend fun rename(from: RemotePath, to: RemotePath): Unit = ioOperation {
        if (from.value != to.value) {
            channel.requireMissing(to)
        }
        channel.rename(from.sftpLiteral(), to.sftpLiteral())
    }

    override suspend fun delete(path: RemotePath): Unit = ioOperation {
        val attributes = channel.lstat(path.sftpLiteral())
        if (attributes.isDir) {
            channel.rmdir(path.sftpLiteral())
        } else {
            channel.rm(path.sftpLiteral())
        }
    }

    override suspend fun upload(
        source: InputStream,
        destination: RemotePath,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    ) {
        val parent = destination.parentOrNull() ?: error("Cannot upload to the root directory")
        val temporary = parent.child(".nyaterm-upload-${UUID.randomUUID()}.part")
        var temporaryMayExist = false
        try {
            ioOperation { channel.requireMissing(destination) }
            transferOperation { transferChannel, job ->
                temporaryMayExist = true
                val monitor = ProgressMonitor(job, onProgress)
                runInterruptible {
                    transferChannel.put(source, temporary.sftpLiteral(), monitor, ChannelSftp.OVERWRITE)
                }
                currentCoroutineContext().ensureActive()
            }
            // Directory mutations and other upload commits share this lock. Never remove destination.
            ioOperation { channel.publishNewFile(temporary, destination) }
        } finally {
            if (temporaryMayExist) {
                // The transfer channel may already have been closed by cancellation.
                // A disconnected server can retain a clearly named .part file, never a partial target.
                withContext(NonCancellable) {
                    runCatching { ioOperation { channel.rm(temporary.sftpLiteral()) } }
                }
            }
        }
    }

    override suspend fun download(
        source: RemotePath,
        destination: OutputStream,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    ): Unit = transferOperation { transferChannel, job ->
        val monitor = ProgressMonitor(job, onProgress)
        runInterruptible { transferChannel.get(source.sftpLiteral(), destination, monitor) }
        currentCoroutineContext().ensureActive()
        destination.flush()
    }

    override suspend fun readEditorSnapshot(path: RemotePath): EditorSnapshot =
        operationMutex.withLock {
            transferOperation { transfer, _ -> runInterruptible { transfer.editorSnapshot(path) } }
        }

    private fun ChannelSftp.editorSnapshot(path: RemotePath): EditorSnapshot {
        val before = lstat(path.sftpLiteral())
        require(before.isReg || before.isLink) { "Only regular text files can be opened" }
        val followed = if (before.isLink) stat(path.sftpLiteral()) else before
        require(followed.isReg) { "Only regular text files can be opened" }
        require(followed.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        val sink = EditorByteSink()
        get(path.sftpLiteral(), sink)
        val after = lstat(path.sftpLiteral())
        val followedAfter = if (after.isLink) stat(path.sftpLiteral()) else after
        require(before.permissions == after.permissions && before.mTime == after.mTime &&
            before.size == after.size && before.uId == after.uId && before.gId == after.gId &&
            followed.size == followedAfter.size && followed.mTime == followedAfter.mTime &&
            sink.size().toLong() == followedAfter.size) { "File changed while reading; reload it" }
        val bytes = sink.toByteArray()
        return EditorSnapshot(bytes, EditorBaseline.from(bytes, after.toRemoteAttributes(path)))
    }

    override suspend fun saveEditorSnapshot(
        path: RemotePath,
        bytes: ByteArray,
        expected: EditorBaseline,
        allowDirectOverwrite: Boolean,
    ): EditorSaveResult {
        require(bytes.size <= EDITOR_MAX_BYTES) { "File exceeds 2 MiB" }
        var commitStarted = false
        return try {
            operationMutex.withLock {
                transferOperation { transfer, _ ->
                    runInterruptible {
                        val current = transfer.editorSnapshot(path)
                        require(!current.baseline.symbolicLink && !expected.symbolicLink) { "Symbolic links are read-only" }
                        if (current.baseline != expected) return@runInterruptible EditorSaveResult.Conflict(current)
                        val parent = path.parentOrNull() ?: error("Cannot edit root")
                        val temporary = parent.child(".nyaterm-editor-${UUID.randomUUID()}.part")
                        var staged = false
                        try {
                            var atomic = channel.getExtension("posix-rename@openssh.com") == "1" &&
                                transfer.getExtension("posix-rename@openssh.com") == "1"
                            if (atomic) {
                                staged = true
                                transfer.put(java.io.ByteArrayInputStream(byteArrayOf()), temporary.sftpLiteral(), ChannelSftp.OVERWRITE)
                                transfer.chmod(0x180, temporary.sftpLiteral()) // 0600 before staging any contents.
                                transfer.put(bytes.inputStream(), temporary.sftpLiteral(), ChannelSftp.OVERWRITE)
                                // Apply owner/group before mode: chown may clear set-id bits.
                                atomic = runCatching {
                                    val attrs = transfer.lstat(temporary.sftpLiteral())
                                    if (attrs.uId != expected.uid) transfer.chown(expected.uid, temporary.sftpLiteral())
                                    if (attrs.gId != expected.gid) transfer.chgrp(expected.gid, temporary.sftpLiteral())
                                    transfer.chmod(expected.permissions and 0xfff, temporary.sftpLiteral())
                                    val restored = transfer.lstat(temporary.sftpLiteral())
                                    restored.uId == expected.uid && restored.gId == expected.gid &&
                                        (restored.permissions and 0xfff) == (expected.permissions and 0xfff)
                                }.getOrDefault(false)
                            }
                            if (!atomic && !allowDirectOverwrite) return@runInterruptible EditorSaveResult.NeedsDirectOverwrite
                            val checked = transfer.editorSnapshot(path)
                            if (checked.baseline != expected) return@runInterruptible EditorSaveResult.Conflict(checked)
                            if (Thread.currentThread().isInterrupted) throw InterruptedException()
                            commitStarted = true
                            if (atomic) {
                                transfer.rename(temporary.sftpLiteral(), path.sftpLiteral())
                            } else {
                                transfer.put(bytes.inputStream(), path.sftpLiteral(), ChannelSftp.OVERWRITE)
                            }
                            val saved = transfer.editorSnapshot(path)
                            check(saved.baseline.sha256 == editorDigest(bytes)) { "Saved contents could not be verified" }
                            EditorSaveResult.Saved(saved)
                        } finally {
                            if (staged) runCatching { transfer.rm(temporary.sftpLiteral()) }
                        }
                    }
                }
            }
        } catch (error: Exception) {
            // Cancellation after commit is also uncertain. Never silently retry an overwrite.
            if (commitStarted) EditorSaveResult.Uncertain(error) else EditorSaveResult.Failed(error)
        }
    }

    override suspend fun refreshConnectionState(): Boolean = withContext(Dispatchers.IO) {
        session.isConnected && channel.isConnected
    }

    override fun close() {
        runCatching { channel.disconnect() }
        runCatching { session.disconnect() }
    }

    private suspend fun <T> ioOperation(block: () -> T): T =
        withContext(Dispatchers.IO) {
            operationMutex.withLock {
                check(session.isConnected && channel.isConnected) {
                    "SFTP connection is no longer available"
                }
                block()
            }
        }

    private suspend fun <T> transferOperation(
        block: suspend (ChannelSftp, Job?) -> T,
    ): T = withContext(Dispatchers.IO) {
        check(session.isConnected) { "SSH connection is no longer available" }
        val transferChannel = session.openChannel("sftp") as ChannelSftp
        AutoCloseable { transferChannel.disconnect() }.useForTransfer {
            runInterruptible { transferChannel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS) }
            block(transferChannel, currentCoroutineContext()[Job])
        }
    }

    private class ProgressMonitor(
        private val job: Job?,
        private val onProgress: (Long) -> Unit,
    ) : SftpProgressMonitor {
        private var transferred = 0L

        override fun init(
            op: Int,
            src: String?,
            dest: String?,
            max: Long,
        ) {
            transferred = 0L
            onProgress(0L)
        }

        override fun count(count: Long): Boolean {
            transferred += count
            onProgress(transferred)
            return job?.isActive != false
        }

        override fun end() {
            if (job?.isActive != false) {
                onProgress(transferred)
            }
        }
    }

    private fun SftpATTRS.toRemoteAttributes(path: RemotePath): RemoteFileAttributes =
        RemoteFileAttributes(
            path = path,
            isDirectory = isDir,
            isSymbolicLink = isLink,
            sizeBytes = size,
            modifiedTimeSeconds = mTime.toLong(),
            permissions = permissions,
            uid = uId,
            gid = gId,
        )

    internal companion object {
        suspend fun connect(
            context: Context,
            host: HostProfile,
            identity: ResolvedSshIdentity,
            onHostKeyVerification: (KnownHostRecord) -> Boolean,
        ): RemoteFileSystem {
            val operation = UUID.randomUUID().toString()
            var result: RemoteFileSystem? = null
            try {
                return withContext(Dispatchers.IO) {
                    suspend fun login() = SshConnectionFactory(context).connect(
                        host = host.hostname,
                        port = host.port,
                        identity = identity,
                        jumpHostId = host.jumpHostId,
                        connectionId = operation,
                        onHostKeyVerification = onHostKeyVerification,
                    )
                    var session = login()
                    try {
                        val channel = session.openChannel("sftp") as ChannelSftp
                        try {
                            channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                        } catch (error: Exception) {
                            channel.disconnect()
                            currentCoroutineContext().ensureActive()
                            if (!subsystemUnavailable(error)) throw error
                            // Dropbear can close the transport asynchronously after rejecting SFTP.
                            session.disconnect()
                            session = login()
                            val fallback = ScpRemoteFileSystem(session)
                            try {
                                fallback.probe()
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                Diagnostics.record(DiagnosticEvent.EXEC_FILE_FAILED, operation, failure)
                                throw java.io.IOException(context.getString(com.nyakang.nyaterm.R.string.files_exec_probe_failed,
                                    failure.message.orEmpty()), failure)
                            }
                            Diagnostics.record(DiagnosticEvent.EXEC_FILE_READY, operation)
                            result = fallback
                            return@withContext fallback
                        }
                        Diagnostics.record(DiagnosticEvent.SFTP_READY, operation)
                        SftpRemoteFileSystem(session, channel).also { result = it }
                    } catch (error: Throwable) {
                        if (error !is kotlinx.coroutines.CancellationException)
                            Diagnostics.record(DiagnosticEvent.SFTP_FAILED, operation, error)
                        runCatching { session.disconnect() }
                        throw error
                    }
                }
            } catch (error: Throwable) {
                // withContext may discard a successful result when its caller was canceled.
                withContext(NonCancellable + Dispatchers.IO) { result?.close() }
                throw error
            }
        }
    }
}

internal fun subsystemUnavailable(error: Exception): Boolean =
    generateSequence<Throwable>(error) { it.cause }.any {
        val message = it.message.orEmpty()
        it is java.io.EOFException || message.contains("channel request failed", true) ||
            message.contains("subsystem", true) || message.contains("inputstream is closed", true) ||
            message.contains("pipe closed", true) || message.contains("stream is closed", true)
    }
