package com.nyakang.nyaterm.service

import com.nyakang.nyaterm.core.diagnostics.*

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.terminal.HostKeyVerificationRequest
import com.nyakang.nyaterm.core.terminal.RemoteSystemInfo
import com.nyakang.nyaterm.core.terminal.TerminalFileContext
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionManager
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import kotlinx.coroutines.flow.StateFlow

class TerminalSessionService : Service() {
    private val binder = LocalBinder()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var manager: TerminalSessionManager
    private var foreground = false
    private var startedForSessions = false

    val sessions: StateFlow<List<TerminalSessionSnapshot>>
        get() = manager.sessions

    val hostKeyVerificationRequests: StateFlow<List<HostKeyVerificationRequest>>
        get() = manager.hostKeyVerificationRequests

    override fun onCreate() {
        super.onCreate()
        Diagnostics.record(DiagnosticEvent.SERVICE_CREATED, fields = mapOf(DiagnosticField.SERVICE_KIND to 0L))
        createNotificationChannel()
        manager = TerminalSessionManager(
            context = applicationContext,
            onStateChanged = ::handleSessionStateChanged,
        )
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startedForSessions = true
        when (intent?.action) {
            ACTION_DISCONNECT_ALL -> {
                manager.closeAll()
            }
            else -> {
                ensureForeground()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Diagnostics.record(DiagnosticEvent.SERVICE_DESTROYED, fields = mapOf(DiagnosticField.SERVICE_KIND to 0L))
        manager.closeAll()
        super.onDestroy()
    }

    fun createSession(
        spec: TerminalLaunchSpec,
        identity: ResolvedSshIdentity,
        sourceHostId: String?,
    ): String {
        if (manager.activeSessions().isEmpty()) {
            ensureStarted()
            ensureForeground()
        }
        return manager.createSession(spec, identity, sourceHostId)
    }

    fun closeSession(id: String) {
        manager.closeSession(id)
    }

    fun removeSession(id: String) {
        manager.removeSession(id)
    }

    fun respondHostKeyVerification(requestId: String, accepted: Boolean) {
        manager.respondHostKeyVerification(requestId, accepted)
    }

    suspend fun probeRemoteSystem(id: String): RemoteSystemInfo? =
        manager.probeRemoteSystem(id)

    internal fun fileContext(id: String): TerminalFileContext? = manager.fileContext(id)

    internal fun controller(id: String): TerminalSession? = manager.controller(id)

    private fun handleSessionStateChanged() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(::handleSessionStateChanged)
            return
        }

        if (manager.activeSessions().isEmpty()) {
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
            }
            if (startedForSessions) {
                stopSelf()
                startedForSessions = false
            }
        } else {
            ensureForeground()
            notificationManager.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun ensureStarted() {
        if (startedForSessions) return
        startedForSessions = true
        ContextCompat.startForegroundService(
            this,
            Intent(this, TerminalSessionService::class.java)
                .setAction(ACTION_KEEP_SESSIONS),
        )
    }

    private fun ensureForeground() {
        if (foreground) return
        val notification = buildNotification()
        try {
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
            Diagnostics.record(DiagnosticEvent.FOREGROUND_STARTED, fields = mapOf(DiagnosticField.SERVICE_KIND to 0L))
        } catch (error: Exception) {
            Diagnostics.record(DiagnosticEvent.FOREGROUND_FAILED, error = error,
                fields = mapOf(DiagnosticField.SERVICE_KIND to 0L))
            throw error
        }
    }

    private fun buildNotification(): Notification {
        val activeSessions = manager.activeSessions()
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            REQUEST_DISCONNECT_ALL,
            Intent(this, TerminalSessionService::class.java)
                .setAction(ACTION_DISCONNECT_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = resources.getQuantityString(
            R.plurals.ssh_session_notification_count,
            activeSessions.size,
            activeSessions.size,
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_splash_mark)
            .setContentTitle(getString(R.string.ssh_session_notification_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                0,
                getString(R.string.ssh_session_notification_disconnect_all),
                disconnectIntent,
            )
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.ssh_session_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.ssh_session_notification_channel_summary)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private val notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    inner class LocalBinder : Binder() {
        fun service(): TerminalSessionService = this@TerminalSessionService
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "ssh_sessions"
        private const val NOTIFICATION_ID = 0x4E59
        private const val REQUEST_OPEN_APP = 0x4E01
        private const val REQUEST_DISCONNECT_ALL = 0x4E02

        private const val ACTION_KEEP_SESSIONS =
            "com.nyakang.nyaterm.action.KEEP_SSH_SESSIONS"
        private const val ACTION_DISCONNECT_ALL =
            "com.nyakang.nyaterm.action.DISCONNECT_ALL_SSH_SESSIONS"
    }
}
