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
 * When the daily limit is exceeded while the user is still inside the blocked app,
 * this service launches [com.example.braindetox.block.BlockActivity] directly.
 * This requires the SYSTEM_ALERT_WINDOW (overlay) permission, which is an explicit
 * Android exemption allowing background activity starts.
 *
 * [BlockAccessibilityService] provides a complementary blocking path that triggers
 * instantly on app switches.
 */
class AppMonitorService : Service() {

    companion object {
        private const val TAG = "AppMonitorService"
        private const val NOTIFICATION_ID = 1
        private const val POLL_INTERVAL_MS = 3_000L   // 3 seconds for fast blocking response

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
    private lateinit var overlayManager: OverlayManager
    private var lastOverlayPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        Log.d("OverlayDebug", "AppMonitorService onCreate")
        Log.d(TAG, "onCreate")
        usageTracker = UsageTracker(this)
        overlayManager = OverlayManager(this)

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
        overlayManager.hide()
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoring() {
        monitorJob?.cancel()
        Log.d("OverlayDebug", "startMonitoring() called, launching coroutine")
        monitorJob = scope.launch {
            Log.d("OverlayDebug", "Monitoring loop started in coroutine")
            val repo = BrainDetoxApplication.instance.repository
            Log.d(TAG, "Monitoring loop started")
            var pollIteration = 0L
            while (isActive) {
                pollIteration++
                try {
                    val tick = usageTracker.tick()
                    Log.d(
                        TAG,
                        "Poll #$pollIteration: fg=${com.example.braindetox.service.BlockAccessibilityService.currentForegroundPackage}, " +
                            "tickPkg=${tick.packageName}, duration=${tick.durationMillis}ms"
                    )

                    if (tick.packageName != null && tick.durationMillis > 0) {
                        Log.d(TAG, "Recording ${tick.durationMillis}ms for ${tick.packageName}")
                        repo.recordUsage(tick.packageName, tick.durationMillis)

                        // Active mid-session blocking:
                        val blockStatus = repo.shouldBlock(tick.packageName)
                        if (blockStatus.shouldBlock && android.provider.Settings.canDrawOverlays(this@AppMonitorService)) {
                            Log.d(TAG, "BLOCKING ${tick.packageName} mid-session from monitor service")
                            com.example.braindetox.block.BlockActivity.showBlockingScreen(
                                this@AppMonitorService,
                                tick.packageName,
                                blockStatus.reason?.name ?: "TIME_LIMIT"
                            )
                        }

                        // Overlay logic
                        val app = repo.getBlockedApp(tick.packageName)
                        Log.d("OverlayDebug", "App lookup for ${tick.packageName}: isBlocked=${app?.isBlocked}, shouldBlock=${blockStatus.shouldBlock}")
                        
                        if (app != null && app.isBlocked && !blockStatus.shouldBlock) {
                            Log.d("OverlayDebug", "App is foregrounded and not blocked: ${tick.packageName}. Triggering overlay update.")
                            Log.d("OverlayDebug", "Instagram overlay check: displayMode=${app.displayMode}, dailyReelLimit=${app.dailyReelLimit}, isBlocked=${app.isBlocked}, shouldBlock=${blockStatus.shouldBlock}")
                            if (app.displayMode == com.example.braindetox.domain.model.DisplayMode.REEL_COUNTER && app.dailyReelLimit != null) {
                                val currentReels = repo.getReelCountForToday(tick.packageName)
                                val bonusReels = com.example.braindetox.BrainDetoxApplication.instance.repository.getChallengeSettings().minutesRewardPerChallenge * 5 // Rough estimate, ideally from challenge_sessions
                                val effectiveReelLimit = app.dailyReelLimit + bonusReels // We should ideally get effectiveReelLimit from repo
                                Log.d("OverlayDebug", "Showing reel overlay: $currentReels Reels")
                                overlayManager.showOrUpdate("$currentReels Reels")
                            } else {
                                val effectiveLimit = repo.getBlockedApp(tick.packageName)?.dailyLimitMinutes ?: app.dailyLimitMinutes
                                // Just a simple proxy:
                                Log.d("OverlayDebug", "Showing timer overlay: ${app.remainingMinutesToday}m left")
                                overlayManager.showOrUpdate("${app.remainingMinutesToday}m left")
                            }
                            lastOverlayPackage = tick.packageName
                        } else {
                            if (lastOverlayPackage != null) {
                                Log.d("OverlayDebug", "Hiding overlay because app is null, not blocked, or should be blocked.")
                                overlayManager.hide()
                                lastOverlayPackage = null
                            }
                        }

                    } else {
                        if (lastOverlayPackage != null) {
                            Log.d("OverlayDebug", "Hiding overlay because package is null or duration is 0.")
                            overlayManager.hide()
                            lastOverlayPackage = null
                        }
                    }
                    updateNotification()
                } catch (e: Exception) {
                    Log.e("OverlayDebug", "Error in monitoring loop: ${e.message}", e)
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
