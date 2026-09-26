package com.nyakang.nyaterm.service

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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FileTransferService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val transferManager
        get() = (application as NyaTermApplication).fileTransferManager
    private var foreground = false
    private lateinit var hyperOsNotificationEnhancer: HyperOsTransferNotificationEnhancer
    private var presentationId: String? = null

    override fun onCreate() {
        super.onCreate()
        hyperOsNotificationEnhancer = HyperOsTransferNotificationEnhancer(this)
        createNotificationChannel()
        serviceScope.launch {
            transferManager.tasks.collectLatest(::handleTasks)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_CANCEL_TASK_ID)?.let(transferManager::cancel)
        val active = activeTasks()
        if (active.isNotEmpty()) {
            updateForeground(active)
        } else {
            presentationId = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleTasks(tasks: List<FileTransferTask>) {
        val active = tasks.filter {
            it.status == FileTransferStatus.QUEUED || it.status == FileTransferStatus.RUNNING
        }
        if (active.isEmpty()) {
            presentationId = null
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
            }
            stopSelf()
        } else {
            updateForeground(active)
        }
    }

    private fun updateForeground(active: List<FileTransferTask>) {
        val notification = buildNotification(active)
        if (!foreground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
        } else {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(active: List<FileTransferTask>): Notification {
        val task = active.last()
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
                .putExtra(EXTRA_CANCEL_TASK_ID, task.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val progressTransferred = task.transferredBytes
        val progressTotal = if (active.size == 1) task.totalBytes else null
        val percent = progressTotal
            ?.takeIf { it > 0L }
            ?.let { ((progressTransferred * 100L) / it).coerceIn(0L, 100L).toInt() }
        val text = if (active.size > 1) {
            getString(R.string.files_transfer_notification_multiple, active.size)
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
            .addAction(0, getString(R.string.files_cancel_transfer), cancelIntent)

        if (percent != null) {
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        val notification = builder.build()
        return hyperOsNotificationEnhancer.enhance(
            notification,
            TransferNotificationContent(
                title = title,
                compactText = text,
                presentationId = ensurePresentationId(),
                fileName = task.name,
                direction = active.map(FileTransferTask::direction).distinct().singleOrNull(),
                transferredBytes = progressTransferred,
                totalBytes = progressTotal,
                activeTaskCount = active.size,
            ),
        )
    }

    private fun activeTasks(): List<FileTransferTask> = transferManager.tasks.value.filter {
        it.status == FileTransferStatus.QUEUED || it.status == FileTransferStatus.RUNNING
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
        private const val EXTRA_CANCEL_TASK_ID = "cancel_task_id"

        fun ensureRunning(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FileTransferService::class.java),
            )
        }
    }
}
