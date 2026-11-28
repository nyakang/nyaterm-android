package com.nyakang.nyaterm.service

import com.nyakang.nyaterm.core.diagnostics.*

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.FileTransferStatus
import com.nyakang.nyaterm.core.files.FileTransferTask
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FileTransferService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val transferManager
        get() = (application as NyaTermApplication).fileTransferManager
    private var foreground = false
    private lateinit var hyperOsNotificationEnhancer: HyperOsTransferNotificationEnhancer
    private var presentationId: String? = null
    private var lastPublishedAt = 0L
    private var lastStates: List<Pair<String, FileTransferStatus>> = emptyList()

    override fun onCreate() {
        super.onCreate()
        Diagnostics.record(DiagnosticEvent.SERVICE_CREATED, fields = mapOf(DiagnosticField.SERVICE_KIND to 1L))
        hyperOsNotificationEnhancer = HyperOsTransferNotificationEnhancer(this)
        createNotificationChannel()
        // Even a tiny transfer may finish before Android delivers the service start.
        enterForeground(NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_splash_mark)
            .setContentTitle(getString(R.string.files_transfer_notification_title))
            .setContentText(getString(R.string.files_transfer_preparing))
            .setOngoing(true)
            .build())
        serviceScope.launch {
            transferManager.tasks.collectLatest(::handleTasks)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(EXTRA_CANCEL_ALL, false) == true) {
            (application as NyaTermApplication).filesWorkspace.cancelAllTransfers()
        } else {
            intent?.getStringExtra(EXTRA_CANCEL_TASK_ID)?.let(transferManager::cancel)
        }
        if (activeTasks().isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Diagnostics.record(DiagnosticEvent.SERVICE_DESTROYED, fields = mapOf(DiagnosticField.SERVICE_KIND to 1L))
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun handleTasks(tasks: List<FileTransferTask>) {
        val active = tasks.filter { it.status.isActive }
        if (active.isEmpty()) {
            presentationId = null
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
            }
            stopSelf()
        } else {
            val states = active.map { it.id to it.status }
            if (states == lastStates) {
                delay((NOTIFICATION_INTERVAL_MS - (SystemClock.elapsedRealtime() - lastPublishedAt)).coerceAtLeast(0))
            }
            updateForeground(active)
            lastStates = states
            lastPublishedAt = SystemClock.elapsedRealtime()
        }
    }

    private suspend fun updateForeground(active: List<FileTransferTask>) {
        val notification = buildNotification(active)
        if (!foreground) enterForeground(notification)
        else notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun enterForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
            Diagnostics.record(DiagnosticEvent.FOREGROUND_STARTED, fields = mapOf(DiagnosticField.SERVICE_KIND to 1L))
        } catch (error: Exception) {
            Diagnostics.record(DiagnosticEvent.FOREGROUND_FAILED, error = error,
                fields = mapOf(DiagnosticField.SERVICE_KIND to 1L))
            throw error
        }
    }

    private suspend fun buildNotification(active: List<FileTransferTask>): Notification {
        val task = active.firstOrNull { it.status == FileTransferStatus.RUNNING } ?: active.first()
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            REQUEST_CANCEL_TASK,
            Intent(this, FileTransferService::class.java)
                .putExtra(EXTRA_CANCEL_TASK_ID, task.id)
                .putExtra(EXTRA_CANCEL_ALL, active.size > 1),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val progressTransferred = task.transferredBytes
        val progressTotal = if (active.size == 1) task.totalBytes else null
        val percent = progressTotal
            ?.takeIf { it > 0L }
            ?.let { (progressTransferred.toDouble() / it * 100.0).coerceIn(0.0, 100.0).toInt() }
        val text = if (active.size > 1) {
            getString(R.string.files_transfer_notification_multiple, active.size)
        } else if (task.status == FileTransferStatus.CANCELING) {
            getString(R.string.files_transfer_canceling)
        } else if (task.status == FileTransferStatus.FINALIZING) {
            getString(R.string.files_transfer_finalizing)
        } else if (task.status == FileTransferStatus.QUEUED) {
            getString(R.string.files_transfer_queued)
        } else {
            if (percent != null) {
                "${task.name} · $percent%"
            } else {
                task.name
            }
        }
        val title = getString(R.string.files_transfer_notification_title)
        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_splash_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (active.any { it.status != FileTransferStatus.CANCELING }) {
            builder.addAction(0, getString(if (active.size > 1) R.string.files_cancel_all_transfers else R.string.files_cancel_transfer), cancelIntent)
        }

        if (percent != null) {
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        val notification = builder.build()
        val content = TransferNotificationContent(
            title = title,
            compactText = text,
            presentationId = ensurePresentationId(),
            fileName = task.name,
            direction = active.map(FileTransferTask::direction).distinct().singleOrNull(),
            transferredBytes = progressTransferred,
            totalBytes = progressTotal,
            activeTaskCount = active.size,
        )
        return withContext(Dispatchers.IO) { hyperOsNotificationEnhancer.enhance(notification, content) }
    }

    private fun activeTasks(): List<FileTransferTask> = transferManager.tasks.value.filter {
        it.status.isActive
    }

    private fun ensurePresentationId(): String =
        presentationId ?: UUID.randomUUID().toString().also { presentationId = it }

    private fun createNotificationChannel() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.files_transfer_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.files_transfer_notification_channel_summary)
                setShowBadge(false)
            },
        )
    }

    private val notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "file_transfers"
        private const val NOTIFICATION_ID = 0x4E5A
        private const val REQUEST_OPEN_APP = 0x4E11
        private const val REQUEST_CANCEL_TASK = 0x4E12
        private const val NOTIFICATION_INTERVAL_MS = 500L
        private const val EXTRA_CANCEL_ALL = "cancel_all"
        private const val EXTRA_CANCEL_TASK_ID = "cancel_task_id"

        fun ensureRunning(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FileTransferService::class.java),
            )
        }
    }
}
