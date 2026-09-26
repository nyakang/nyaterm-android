package com.nyakang.nyaterm.core.files

import android.content.Context
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.SftpProgressMonitor
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.ssh.SshConnectionFactory
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal class SftpRemoteFileSystem private constructor(
    private val session: Session,
    private val channel: ChannelSftp,
) : RemoteFileSystem {
    private val operationMutex = Mutex()
    private val transferSemaphore = Semaphore(MAX_TRANSFER_CHANNELS)

    override suspend fun home(): RemotePath = ioOperation {
        RemotePath(channel.home)
    }

    override suspend fun list(path: RemotePath): List<RemoteFileEntry> = ioOperation {
        @Suppress("UNCHECKED_CAST")
        val entries = channel.ls(path.value) as java.util.Vector<ChannelSftp.LsEntry>
        entries.asSequence()
            .filterNot { it.filename == "." || it.filename == ".." }
            .map { entry ->
                RemoteFileEntry(
                    name = entry.filename,
                    path = path.child(entry.filename),
                    isDirectory = entry.attrs.isDir,
                    isSymbolicLink = entry.attrs.isLink,
                    sizeBytes = entry.attrs.size,
                    modifiedTimeSeconds = entry.attrs.mTime.toLong(),
                    permissions = entry.attrs.permissions,
                )
            }
            .sortedWith(
                compareByDescending<RemoteFileEntry> { it.isDirectory }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            .toList()
    }

    override suspend fun stat(path: RemotePath): RemoteFileAttributes = ioOperation {
        channel.lstat(path.value).toRemoteAttributes(path)
    }

    override suspend fun createFile(path: RemotePath): Unit = ioOperation {
        channel.requireMissing(path)
        channel.put(path.value).use { }
    }

    override suspend fun createDirectory(path: RemotePath): Unit = ioOperation {
        channel.requireMissing(path)
        channel.mkdir(path.value)
    }

    override suspend fun rename(from: RemotePath, to: RemotePath): Unit = ioOperation {
        if (from.value != to.value) {
            channel.requireMissing(to)
        }
        channel.rename(from.value, to.value)
    }

    override suspend fun delete(path: RemotePath): Unit = ioOperation {
        val attributes = channel.lstat(path.value)
        if (attributes.isDir) {
            channel.rmdir(path.value)
        } else {
            channel.rm(path.value)
        }
    }

    override suspend fun upload(
        source: InputStream,
        destination: RemotePath,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    ): Unit = transferOperation { transferChannel, job ->
        transferChannel.requireMissing(destination)
        try {
            val monitor = ProgressMonitor(job, totalBytes, onProgress)
            transferChannel.put(
                source,
                destination.value,
                monitor,
                ChannelSftp.OVERWRITE,
            )
            if (job?.isActive == false) {
                throw CancellationException("SFTP upload canceled")
            }
        } catch (error: Throwable) {
            // A canceled or failed upload must not leave a file that looks complete.
            runCatching { transferChannel.rm(destination.value) }
            throw error
        }
    }

    override suspend fun download(
        source: RemotePath,
        destination: OutputStream,
        totalBytes: Long?,
        onProgress: (Long) -> Unit,
    ): Unit = transferOperation { transferChannel, job ->
        val monitor = ProgressMonitor(job, totalBytes, onProgress)
        transferChannel.get(
            source.value,
            destination,
            monitor,
        )
        if (job?.isActive == false) {
            throw CancellationException("SFTP download canceled")
        }
        destination.flush()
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
        block: (ChannelSftp, Job?) -> T,
    ): T = withContext(Dispatchers.IO) {
        transferSemaphore.withPermit {
            check(session.isConnected) { "SSH connection is no longer available" }
            val transferChannel = session.openChannel("sftp") as ChannelSftp
            try {
                transferChannel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                block(transferChannel, currentCoroutineContext()[Job])
            } finally {
                runCatching { transferChannel.disconnect() }
            }
        }
    }

    private fun ChannelSftp.requireMissing(path: RemotePath) {
        try {
            lstat(path.value)
            throw IllegalArgumentException("Remote path already exists: ${path.value}")
        } catch (error: SftpException) {
            if (error.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) {
                throw error
            }
        }
    }

    private class ProgressMonitor(
        private val job: Job?,
        private val expectedBytes: Long?,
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
            onProgress(
                expectedBytes
                    ?.let { transferred.coerceAtMost(it) }
                    ?: transferred,
            )
            return job?.isActive != false
        }

        override fun end() {
            if (job?.isActive != false) {
                expectedBytes?.let(onProgress)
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
        private const val MAX_TRANSFER_CHANNELS = 2

        suspend fun connect(
            context: Context,
            host: HostProfile,
            identity: ResolvedSshIdentity,
            onHostKeyVerification: (KnownHostRecord) -> Boolean,
        ): SftpRemoteFileSystem = withContext(Dispatchers.IO) {
            val session = SshConnectionFactory(context).connect(
                host = host.hostname,
                port = host.port,
                identity = identity,
                connectionId = "sftp-${UUID.randomUUID()}",
                onHostKeyVerification = onHostKeyVerification,
            )
            try {
                val channel = session.openChannel("sftp") as ChannelSftp
                channel.connect(SshConnectionFactory.CONNECT_TIMEOUT_MS)
                SftpRemoteFileSystem(session, channel)
            } catch (error: Throwable) {
                runCatching { session.disconnect() }
                throw error
            }
        }
    }
}
