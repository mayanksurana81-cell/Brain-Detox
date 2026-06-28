package com.example.braindetox.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.MainActivity
import com.example.braindetox.R
import com.example.braindetox.core.UsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that polls the current foreground app every [POLL_INTERVAL_MS]
 * and records accumulated usage time to the database.
 *
 * This service does NOT launch BlockActivity.  Blocking is handled exclusively
 * by [BlockAccessibilityService] which reacts to window-change events in
 * real time and has the system-level privilege to start activities.
 */
class AppMonitorService : Service() {

    companion object {
        private const val TAG = "AppMonitorService"
        private const val NOTIFICATION_ID = 1
        private const val POLL_INTERVAL_MS = 5_000L   // 5 seconds for accurate tracking

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private lateinit var usageTracker: UsageTracker

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        usageTracker = UsageTracker(this)

        val notification = buildNotification("Monitoring active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand")
        return START_STICKY
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val repo = BrainDetoxApplication.instance.repository
            Log.d(TAG, "Monitoring loop started")
            while (isActive) {
                try {
                    val tick = usageTracker.tick()
                    if (tick.packageName != null && tick.durationMillis > 0) {
                        Log.d(TAG, "Recording ${tick.durationMillis}ms for ${tick.packageName}")
                        repo.recordUsage(tick.packageName, tick.durationMillis)
                    }
                    updateNotification()
                } catch (e: Exception) {
                    Log.e(TAG, "Error in monitoring loop", e)
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun updateNotification() {
        scope.launch {
            try {
                val repo = BrainDetoxApplication.instance.repository
                val remaining = repo.getTotalRemainingMinutes()
                val text = if (remaining > 0) {
                    "$remaining min remaining across blocked apps"
                } else {
                    "Daily limits reached — stay mindful!"
                }
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(NOTIFICATION_ID, buildNotification(text))
            } catch (_: Exception) {
                // Ignore notification update failures
            }
        }
    }

    private fun buildNotification(content: String): Notification {
        val channelId = createChannelIfNeeded()
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createChannelIfNeeded(): String {
        val channelId = "brain_detox_monitor"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(channelId) == null) {
                val channel = NotificationChannel(
                    channelId,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
                manager.createNotificationChannel(channel)
            }
        }
        return channelId
    }
}
