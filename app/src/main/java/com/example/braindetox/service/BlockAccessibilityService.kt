package com.example.braindetox.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.block.BlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accessibility service that is the **single authority** for blocking apps.
 *
 * On every TYPE_WINDOW_STATE_CHANGED event it:
 * 1. Records usage time for the *previous* foreground app (event-driven, no polling lag).
 * 2. Checks whether the *new* foreground app should be blocked.
 * 3. If blocked → launches BlockActivity immediately.
 *
 * This service has the system-level privilege to start activities from the
 * background, unlike a regular foreground Service which is restricted on
 * Android 10+.
 */
class BlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "BlockAccessService"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Track which package was last in the foreground and when it started */
    private var currentForegroundPackage: String? = null
    private var foregroundSinceMillis: Long = 0L

    /** Debounce: don't fire BlockActivity repeatedly for the same package */
    private var lastBlockedPackage: String? = null
    private var lastBlockTimeMillis: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val newPackage = event.packageName?.toString() ?: return

        // Ignore our own app's activities (BlockActivity, MathChallengeActivity, etc.)
        if (newPackage == applicationContext.packageName) return

        // Ignore system UI packages (status bar, keyboard, etc.)
        if (newPackage.startsWith("com.android.systemui") ||
            newPackage.startsWith("com.google.android.inputmethod")) return

        val now = System.currentTimeMillis()

        scope.launch {
            try {
                val repo = BrainDetoxApplication.instance.repository

                // --- Step 1: Record usage for the PREVIOUS foreground app ---
                val prevPackage = currentForegroundPackage
                if (prevPackage != null && foregroundSinceMillis > 0) {
                    val elapsed = now - foregroundSinceMillis
                    if (elapsed > 1_000) { // Ignore sub-second flickers
                        Log.d(TAG, "Recording ${elapsed}ms usage for $prevPackage")
                        repo.recordUsage(prevPackage, elapsed)
                    }
                }

                // --- Step 2: Update current foreground tracking ---
                currentForegroundPackage = newPackage
                foregroundSinceMillis = now

                // --- Step 3: Check if the NEW foreground app should be blocked ---
                if (repo.shouldBlock(newPackage)) {
                    // Debounce: don't spam BlockActivity for the same package
                    if (newPackage == lastBlockedPackage &&
                        now - lastBlockTimeMillis < 3_000) {
                        Log.d(TAG, "Debounce: skipping block for $newPackage")
                        return@launch
                    }

                    Log.d(TAG, "BLOCKING $newPackage — launching BlockActivity")
                    lastBlockedPackage = newPackage
                    lastBlockTimeMillis = now
                    BlockActivity.showBlockingScreen(
                        this@BlockAccessibilityService,
                        newPackage
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing accessibility event", e)
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "onInterrupt")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Accessibility service connected and active")
    }
}
