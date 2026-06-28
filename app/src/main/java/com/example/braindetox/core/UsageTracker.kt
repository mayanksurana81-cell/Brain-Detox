package com.example.braindetox.core

import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log

/**
 * Lightweight foreground-app detector that uses queryUsageStats() instead of
 * queryEvents().  queryUsageStats() is fast (returns pre-aggregated data) and
 * reliably tells us which package was most recently in the foreground.
 *
 * tick() returns an incremental delta of how many milliseconds the current
 * foreground app has been active since the previous call.
 */
class UsageTracker(context: Context) {

    companion object {
        private const val TAG = "UsageTracker"
    }

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastTickTimeMillis: Long = System.currentTimeMillis()
    private var lastForegroundPackage: String? = null

    /**
     * Returns the package name currently in the foreground by checking the
     * most-recently-used app in the last 60 seconds of UsageStats data.
     */
    fun getForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        // Query the last 60 seconds — small window = fast, but enough data
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            now - 60_000,
            now
        )
        if (stats.isNullOrEmpty()) {
            Log.d(TAG, "getForegroundPackage: no usage stats returned (permission missing?)")
            return null
        }

        // The app with the most recent lastTimeUsed is the current foreground app
        val recent = stats
            .filter { it.lastTimeUsed > 0 }
            .maxByOrNull { it.lastTimeUsed }

        return recent?.packageName
    }

    /**
     * Call every N seconds from the monitor loop.
     * Returns which package is in the foreground and how many millis have
     * elapsed since the last tick (attributed to that package).
     */
    fun tick(): ActiveSessionTick {
        val current = getForegroundPackage()
        val now = System.currentTimeMillis()
        val delta = now - lastTickTimeMillis
        lastTickTimeMillis = now

        // Only attribute time if the same app was in the foreground last tick too.
        // This avoids crediting the full delta to an app that just switched in.
        val attributedMillis = if (current != null && current == lastForegroundPackage) {
            delta
        } else {
            0L
        }

        lastForegroundPackage = current

        Log.d(TAG, "tick: pkg=$current, delta=${delta}ms, attributed=${attributedMillis}ms")

        return ActiveSessionTick(
            packageName = current,
            durationMillis = attributedMillis
        )
    }
}

data class ActiveSessionTick(
    val packageName: String?,
    val durationMillis: Long
)
