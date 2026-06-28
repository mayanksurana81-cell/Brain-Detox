package com.example.braindetox.core

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

class UsageTracker(context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastForegroundPackage: String? = null
    private var sessionStartMillis: Long = 0L

    fun getForegroundPackage(): String? {
        val end = System.currentTimeMillis()
        val start = end - 10_000
        val events = usageStatsManager.queryEvents(start, end)
        val event = UsageEvents.Event()
        var lastPackage: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            ) {
                lastPackage = event.packageName
            }
        }
        return lastPackage
    }

    /**
     * Returns elapsed foreground time in millis for the current session if the
     * foreground app changed, otherwise null.
     */
    fun tick(): UsageTickResult {
        val current = getForegroundPackage()
        val now = System.currentTimeMillis()

        if (current == lastForegroundPackage) {
            return UsageTickResult(currentPackage = current, completedSession = null)
        }

        val completed = if (lastForegroundPackage != null && sessionStartMillis > 0) {
            CompletedSession(
                packageName = lastForegroundPackage!!,
                durationMillis = now - sessionStartMillis
            )
        } else {
            null
        }

        lastForegroundPackage = current
        sessionStartMillis = if (current != null) now else 0L

        return UsageTickResult(currentPackage = current, completedSession = completed)
    }

    fun flushCurrentSession(): CompletedSession? {
        val now = System.currentTimeMillis()
        val pkg = lastForegroundPackage ?: return null
        if (sessionStartMillis <= 0) return null
        val session = CompletedSession(pkg, now - sessionStartMillis)
        lastForegroundPackage = null
        sessionStartMillis = 0L
        return session
    }
}

data class UsageTickResult(
    val currentPackage: String?,
    val completedSession: CompletedSession?
)

data class CompletedSession(
    val packageName: String,
    val durationMillis: Long
)
