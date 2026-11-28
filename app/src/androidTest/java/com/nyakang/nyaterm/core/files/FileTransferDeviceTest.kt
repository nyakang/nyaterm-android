package com.nyakang.nyaterm.core.files

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.files.FilesViewModel
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Requires an isolated test server and a separate applicationId; never uses saved user hosts. */
@RunWith(AndroidJUnit4::class)
class FileTransferDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private val workspace get() = app.filesWorkspace
    private val manager get() = app.fileTransferManager
    private val resolver get() = app.contentResolver
    private val args get() = InstrumentationRegistry.getArguments()
    private val documents = mutableListOf<Uri>()
    private var activity: Activity? = null

    @Before
    fun setUp(): Unit = runBlocking {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        assumeTrue(args.containsKey("sftpPort"))
        activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val granted = CompletableDeferred<Unit>()
        instrumentation.context.sendOrderedBroadcast(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, TransferTestGrantReceiver::class.java.name)),
            null,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) { granted.complete(Unit) }
            },
            Handler(Looper.getMainLooper()), 0, null, null,
        )
        withTimeout(5000) { granted.await() }
        onMain { workspace.disconnect() }
        until { manager.tasks.value.none { it.status.isActive } }
        onMain { workspace.clearFinishedTransfers() }
        connect()
    }

    @After
    fun tearDown(): Unit = runBlocking {
        if (!app.packageName.endsWith(".transferaudit") || !args.containsKey("sftpPort")) return@runBlocking
        onMain { workspace.cancelAllTransfers() }
        until { manager.tasks.value.none { it.status.isActive } }
        documents.forEach { uri -> runCatching {
            val renamed = DocumentsContract.renameDocument(resolver, uri, "cleanup-${UUID.randomUUID()}") ?: uri
            DocumentsContract.deleteDocument(resolver, renamed)
        } }
        onMain { workspace.disconnect(); activity?.finish() }
    }

    @Test
    fun downloadTruncatesDestinationAndCleansNetworkAndWriteFailures(): Unit = runBlocking {
        val output = document("download")
        resolver.openOutputStream(output, "wt")!!.use { it.write(ByteArray(128) { 9 }) }
        download("remote.txt", output)
        until { manager.tasks.value.lastOrNull()?.status == FileTransferStatus.COMPLETED }
        assertEquals("device-transfer-test", resolver.openInputStream(output)!!.bufferedReader().use { it.readText() })

        val missing = document("missing")
        download("does-not-exist", missing)
        until { manager.tasks.value.lastOrNull()?.status == FileTransferStatus.FAILED }
        assertFalse(exists(missing))

        val refused = document("refuse-write")
        download("remote.txt", refused)
        until { manager.tasks.value.lastOrNull()?.status == FileTransferStatus.FAILED && manager.tasks.value.last().remotePath.name == "remote.txt" }
        assertFalse(exists(refused))
    }

    @Test
    fun providerDeletionFailureIsVisible(): Unit = runBlocking {
        val output = document("refuse-delete")
        download("does-not-exist", output)
        until { manager.tasks.value.lastOrNull()?.status == FileTransferStatus.FAILED }
        assertTrue(exists(output))
        assertTrue(manager.tasks.value.last().errorMessage!!.contains(app.getString(R.string.files_download_cleanup_failed)))
    }

    @Test
    fun cancelingQueuedDownloadRemovesPickerDocument(): Unit = runBlocking {
        val release = CompletableDeferred<Unit>()
        try {
            repeat(2) { number ->
                manager.enqueue(FileTransferDirection.UPLOAD, "block-$number", RemotePath("/block-$number"), null) { release.await() }
            }
            until { manager.tasks.value.count { it.status == FileTransferStatus.RUNNING } == 2 }
            val output = document("queued")
            download("remote.txt", output)
            val task = manager.tasks.value.last()
            assertEquals(FileTransferStatus.QUEUED, task.status)
            onMain { workspace.cancelTransfer(task.id) }
            until { manager.tasks.value.last().status == FileTransferStatus.CANCELED }
            assertFalse(exists(output))
        } finally { release.complete(Unit) }
    }

    @Test
    fun uploadContinuesAfterActivityAndViewModelAreDestroyed(): Unit = runBlocking {
        val source = document("slow-lifecycle")
        val original = workspace
        onMain {
            workspace.prepareUpload()
            workspace.upload(listOf(source))
        }
        until { (manager.tasks.value.lastOrNull()?.transferredBytes ?: 0L) > 0 }
        onMain {
            val store = ViewModelStore()
            store.put("files", FilesViewModel(app))
            store.clear()
            activity!!.finish()
        }
        until { manager.tasks.value.lastOrNull()?.status == FileTransferStatus.COMPLETED }
        assertEquals(4L * 1024 * 1024, manager.tasks.value.last().transferredBytes)
        onMain { assertSame(original, FilesViewModel(app).workspace) }
        assertEquals(FilesConnectionStatus.CONNECTED, workspace.state.value.status)
    }

    @Test
    fun batchNotificationCancelsEveryTaskAndStopsAfterCleanup(): Unit = runBlocking {
        val first = document("slow-cancel-a")
        val second = document("slow-cancel-b")
        onMain { workspace.prepareUpload(); workspace.upload(listOf(first, second)) }
        val notifications = app.getSystemService(NotificationManager::class.java)
        until {
            notifications.activeNotifications.any { notification ->
                notification.notification.actions?.any { it.title.toString() == app.getString(R.string.files_cancel_all_transfers) } == true
            }
        }
        val action = notifications.activeNotifications.flatMap { it.notification.actions?.toList().orEmpty() }
            .first { it.title.toString() == app.getString(R.string.files_cancel_all_transfers) }
        action.actionIntent.send()
        until { manager.tasks.value.size == 2 && manager.tasks.value.all { it.status == FileTransferStatus.CANCELED } }
        until { notifications.activeNotifications.none { it.id == 0x4E5A } }
        onMain { workspace.refresh() }
        until { !workspace.state.value.isLoadingDirectory }
        assertFalse(workspace.state.value.entries.any { it.name.startsWith(".nyaterm-upload-") })
        assertFalse(workspace.state.value.entries.any { it.name == DocumentsContract.getDocumentId(first) || it.name == DocumentsContract.getDocumentId(second) })
    }

    @Test
    fun retryRequiresMatchingConnectionAndUsesFreshSession(): Unit = runBlocking {
        val output = document("retry")
        download("does-not-exist", output)
        until { manager.tasks.value.lastOrNull()?.retryAvailable == true }
        val task = manager.tasks.value.last()
        onMain { workspace.disconnect() }
        assertFalse(manager.tasks.value.last().retryAvailable)
        connect(hostname = "localhost")
        assertFalse(manager.tasks.value.last().retryAvailable)
        onMain { workspace.disconnect() }
        connect()
        until { manager.tasks.value.last().retryAvailable }
        val replacement = document("retry-new-destination")
        onMain {
            assertEquals(task.name, workspace.retryTransfer(task.id))
            workspace.finishDownload(replacement)
        }
        until { manager.tasks.value.last().id != task.id && manager.tasks.value.last().status == FileTransferStatus.FAILED }
        // It reached the requested path on the fresh connection, rather than using a closed session.
        assertFalse(manager.tasks.value.last().errorMessage!!.contains("connection", ignoreCase = true))
        assertFalse(exists(replacement))
    }

    private suspend fun connect(hostname: String = "127.0.0.1") {
        val username = args.getString("sftpUser") ?: "root"
        val host = HostProfile("transfer-test", "Transfer test", hostname, args.getString("sftpPort")!!.toInt(), username)
        val identity = ResolvedSshIdentity(username, ResolvedSshAuth.PublicKey(Base64.decode(args.getString("sftpKey"), Base64.DEFAULT), null))
        onMain { workspace.connect(host, identity, RemotePath(args.getString("remoteDirectory")!!)) }
        until {
            workspace.state.value.hostKeyVerification?.let { onMain { workspace.respondHostKeyVerification(true) } }
            check(workspace.state.value.status != FilesConnectionStatus.FAILED) { workspace.state.value.errorMessage.orEmpty() }
            workspace.state.value.status == FilesConnectionStatus.CONNECTED
        }
    }

    private fun document(prefix: String): Uri {
        val parent = DocumentsContract.buildDocumentUri("com.nyakang.nyaterm.transfer.tests.documents", "root")
        return DocumentsContract.createDocument(resolver, parent, "application/octet-stream", "$prefix-${UUID.randomUUID()}")!!.also { documents += it }
    }

    private fun download(name: String, destination: Uri) = onMain {
        val path = RemotePath(args.getString("remoteDirectory")!!).child(name)
        workspace.prepareDownload(RemoteFileEntry(name, path, false, false, 20, 0, 0))
        workspace.finishDownload(destination)
    }

    private fun exists(uri: Uri): Boolean = runCatching { resolver.query(uri, null, null, null, null)?.use { it.moveToFirst() } == true }.getOrDefault(false)
    private fun onMain(action: () -> Unit) = instrumentation.runOnMainSync(action)
    private suspend fun until(condition: () -> Boolean) = withTimeout(20_000) { while (!condition()) delay(25) }
}
