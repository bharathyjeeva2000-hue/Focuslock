package com.focuslock.app.service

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
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.MainActivity
import com.focuslock.app.domain.model.ActiveSessionState
import com.focuslock.app.domain.model.SessionRunState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var watchdogJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForegroundCompat(buildNotification(ActiveSessionState(), protectedCount = 0))

        val app = application as FocusLockApplication
        observerJob = scope.launch {
            combine(
                app.sessionEngine.activeSession,
                app.repository.observeAllAppSettings()
            ) { session, apps ->
                session to apps.count { it.protectionEnabled }
            }.collect { (session, protectedCount) ->
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildNotification(session, protectedCount))
            }
        }

        watchdogJob = scope.launch {
            while (isActive) {
                delay(15_000L)
                app.sessionEngine.onTimeOrDateChanged()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FocusLock Session Guard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays active app session countdown and protection status"
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(session: ActiveSessionState, protectedCount: Int): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title: String
        val content: String
        if (session.state == SessionRunState.RUNNING) {
            val mins = session.remainingSeconds / 60
            val secs = session.remainingSeconds % 60
            title = "${session.appName} • %02d:%02d left".format(mins, secs)
            content = "Session ${session.sessionNumberToday} of ${session.sessionsAllowedToday} active"
        } else if (session.state == SessionRunState.PAUSED) {
            val mins = session.remainingSeconds / 60
            val secs = session.remainingSeconds % 60
            title = "${session.appName} • Paused (%02d:%02d)".format(mins, secs)
            content = "Timer paused while app is in background"
        } else {
            title = "FocusLock Protection Active"
            content = "$protectedCount protected app${if (protectedCount == 1) "" else "s"} monitored"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        observerJob?.cancel()
        watchdogJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "focuslock_guard_channel"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, FocusMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
