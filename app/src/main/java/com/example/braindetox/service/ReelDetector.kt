package com.example.braindetox.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.block.BlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Reel detection via lightweight identity extraction and a two-phase confirmation pipeline.
 *
 * ## Detection Philosophy
 * The detector determines whether the user transitioned from the current reel to another.
 * It is a local comparison problem. We extract only stable reel content to create a
 * lightweight ReelIdentity.
 *
 * ## Reels Surface & Creator Extraction
 * Verified against English pattern: "^Reel by (.+?)\\. Double tap to play or pause\\.$"
 *
 * ## Caption Extraction
 * Dynamic UI and Chrome are filtered out. We pick the longest meaningful text as caption.
 *
 * ## Overlay Detection
 * Structural detection of modals (comments, share sheets, etc.) stops identity generation.
 *
 * ## Recent Identity Deque (Phase 2 - currently pending)
 * Will use a fixed-size deque of size 3 to suppress duplicates (bounce-back).
 *
 * ## Confirmation State Machine
 * 1. Build ReelIdentity.
 * 2. Store as pending.
 * 3. On next stabilization, if matches pending, confirm it.
 * 4. Compare with last accepted (or deque). If new, increment.
 */
class ReelDetector(
    private val accessibilityService: AccessibilityService
) {
    companion object {
        private const val TAG = "ReelDetector"

        private const val DEBOUNCE_MS = 350L
        private const val PENDING_TIMEOUT_MS = 3000L
        private const val FORCED_CONFIRM_DELAY_MS = 500L
        private const val LOG_FULL_TREE = true

        private val REEL_SURFACE_REGEX = Regex("^Reel by (.+?)\\. Double tap to play or pause\\.$")
    }

    // ── Data classes ──────────────────────────────────────────────────────

    data class ReelIdentity(
        val creator: String,
        val caption: String?
    )

    data class TimestampedIdentity(
        val identity: ReelIdentity,
        val capturedAt: Long
    )

    // ── Stats ─────────────────────────────────────────────────────────────

    private var statsEvents = 0
    private var statsSkippedNotReels = 0
    private var statsSkippedOverlay = 0
    private var statsSkippedNoCreator = 0
    private var statsIdentitiesBuilt = 0
    private var statsPendingExpired = 0
    private var statsPendingIdentityMismatch = 0
    private var statsConfirmedReels = 0
    private var statsRejectedIdentities = 0

    // ── State ─────────────────────────────────────────────────────────────

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pendingIdentity: TimestampedIdentity? = null
    // Phase 2: Fixed-size deque for the last 3 accepted identities
    private val recentIdentities = ArrayDeque<ReelIdentity>(3)

    private val debounceRunnable = Runnable { onDebounceExpired() }
    private val forcedConfirmRunnable = Runnable { onForcedConfirmExpired() }

    // ── Public API ────────────────────────────────────────────────────────

    fun onAccessibilityEvent(event: AccessibilityEvent) {
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        statsEvents++
        mainHandler.removeCallbacks(debounceRunnable)
        mainHandler.postDelayed(debounceRunnable, DEBOUNCE_MS)
    }

    fun reset() {
        mainHandler.removeCallbacks(debounceRunnable)
        mainHandler.removeCallbacks(forcedConfirmRunnable)
        pendingIdentity = null
        recentIdentities.clear()
        Log.d(TAG, "Reset: cleared pendingIdentity and recentIdentities")
        printStats()
    }

    // ── Debounce handler ──────────────────────────────────────────────────

    private fun onDebounceExpired() {
        val root = accessibilityService.rootInActiveWindow
        if (root == null) {
            Log.d(TAG, "Debounce fired but rootInActiveWindow is null — skipping")
            return
        }

        try {
            if (LOG_FULL_TREE) {
                Log.d(TAG, "--- Begin Node Tree ---")
                logNodeTree(root, 0)
                Log.d(TAG, "--- End Node Tree ---")
            }

            val identity = buildIdentity(root)
            if (identity == null) {
                // Skips are logged inside buildIdentity
                return
            }

            statsIdentitiesBuilt++
            Log.d(TAG, buildString {
                appendLine("Identity Built")
                appendLine("  Creator: ${identity.creator}")
                append("  Caption: ${identity.caption}")
            })

            processIdentity(identity)
        } finally {
            root.recycle()
        }
    }

    // ── Forced confirmation ───────────────────────────────────────────────

    /**
     * Fires once, 500ms after a pending identity is first stored.
     * Performs a fresh tree traversal and feeds the result through the
     * existing [processIdentity] path — no confirmation logic is bypassed.
     */
    private fun onForcedConfirmExpired() {
        val root = accessibilityService.rootInActiveWindow
        if (root == null) {
            Log.d(TAG, "Forced confirm fired but rootInActiveWindow is null — skipping")
            return
        }

        try {
            if (LOG_FULL_TREE) {
                Log.d(TAG, "--- Begin Node Tree (Forced Confirm) ---")
                logNodeTree(root, 0)
                Log.d(TAG, "--- End Node Tree (Forced Confirm) ---")
            }

            val identity = buildIdentity(root)
            if (identity == null) {
                // Skips are logged inside buildIdentity
                return
            }

            statsIdentitiesBuilt++
            Log.d(TAG, buildString {
                appendLine("Identity Built (Forced Confirm)")
                appendLine("  Creator: ${identity.creator}")
                append("  Caption: ${identity.caption}")
            })

            processIdentity(identity)
        } finally {
            root.recycle()
        }
    }

    // ── Two-phase confirmation ────────────────────────────────────────────

    private fun processIdentity(identity: ReelIdentity) {
        // Cancel any outstanding forced confirm — either we're confirming
        // naturally, or we're replacing the pending it was meant to confirm.
        mainHandler.removeCallbacks(forcedConfirmRunnable)

        val now = System.currentTimeMillis()
        val currentPending = pendingIdentity

        // Phase 1: No pending identity
        if (currentPending == null) {
            pendingIdentity = TimestampedIdentity(identity, now)
            Log.d(TAG, "Decision: Pending (first identity stored, awaiting confirmation)")
            // Schedule one guaranteed confirmation attempt
            mainHandler.postDelayed(forcedConfirmRunnable, FORCED_CONFIRM_DELAY_MS)
            return
        }

        // Pending has expired
        if (now - currentPending.capturedAt > PENDING_TIMEOUT_MS) {
            val elapsed = now - currentPending.capturedAt
            val wouldHaveMatched = identity == currentPending.identity
            Log.d(TAG, buildString {
                appendLine("========== Pending Expired ==========")
                appendLine("Pending Creator : ${currentPending.identity.creator}")
                appendLine("Pending Caption : ${currentPending.identity.caption}")
                appendLine("Current Creator : ${identity.creator}")
                appendLine("Current Caption : ${identity.caption}")
                appendLine("Elapsed Time    : ${elapsed}ms")
                appendLine("Would identities have matched? ${if (wouldHaveMatched) "YES" else "NO"}")
                append("====================================")
            })
            pendingIdentity = TimestampedIdentity(identity, now)
            statsPendingExpired++
            Log.d(TAG, "Decision: Pending replaced (previous pending expired after ${PENDING_TIMEOUT_MS}ms)")
            return
        }

        // Phase 2: Compare current to pending
        if (identity != currentPending.identity) {
            Log.d(TAG, buildString {
                appendLine("========== Pending Identity Mismatch ==========")
                appendLine("Pending Creator : ${currentPending.identity.creator}")
                appendLine("Pending Caption : ${currentPending.identity.caption}")
                appendLine("Current Creator : ${identity.creator}")
                appendLine("Current Caption : ${identity.caption}")
                appendLine("Reason: Identity changed before confirmation")
                append("==============================================")
            })
            pendingIdentity = TimestampedIdentity(identity, now)
            statsPendingIdentityMismatch++
            Log.d(TAG, "Decision: Pending replaced (UI still settling)")
            return
        }

        // Stabilized. Phase 2 logic: compare to deque
        if (recentIdentities.contains(identity)) {
            pendingIdentity = null
            statsRejectedIdentities++
            Log.d(TAG, "Decision: Rejected (Already present in recent deque)")
            return
        }

        // Confirmed new reel
        if (recentIdentities.size >= 3) {
            recentIdentities.removeLast()
        }
        recentIdentities.addFirst(identity)
        pendingIdentity = null
        statsConfirmedReels++
        Log.d(TAG, "Decision: Incremented (Creator/Caption changed)")
        printStats()

        scope.launch {
            try {
                val repo = BrainDetoxApplication.instance.repository
                repo.incrementReelCount("com.instagram.android")
                val newCount = repo.getReelCountForToday("com.instagram.android")
                Log.d(TAG, "Reel count after increment: $newCount")

                val status = repo.shouldBlock("com.instagram.android")
                if (status.shouldBlock &&
                    status.reason == com.example.braindetox.domain.model.BlockReason.REEL_LIMIT
                ) {
                    if (BlockActivity.isBlockScreenActive) return@launch
                    Log.d(TAG, "BLOCKING com.instagram.android due to REEL_LIMIT")
                    BlockActivity.showBlockingScreen(
                        accessibilityService,
                        "com.instagram.android",
                        status.reason.name
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error incrementing reel count", e)
            }
        }
    }

    // ── Identity extraction ────────────────────────────────────────────

    private fun buildIdentity(root: AccessibilityNodeInfo): ReelIdentity? {
        val collector = NodeCollector()
        collectNodes(root, collector)

        if (collector.isOverlayOpen) {
            statsSkippedOverlay++
            Log.d(TAG, "SKIPPED: Overlay open")
            return null
        }

        if (collector.creator == null) {
            if (collector.sawReelSurface) {
                statsSkippedNoCreator++
                Log.d(TAG, "SKIPPED: Creator unavailable (saw surface but no creator matched)")
            } else {
                statsSkippedNotReels++
                Log.d(TAG, "SKIPPED: Not on Reels surface")
            }
            return null
        }

        var bestCaption: String? = null
        for (text in collector.captionCandidates) {
            if (!isDynamicOrChrome(text) && text != collector.creator) {
                if (bestCaption == null || text.length > bestCaption.length) {
                    // Arbitrary minimum length to avoid picking up random short UI fragments 
                    // if they bypassed isDynamicOrChrome.
                    if (text.length > 5) {
                        bestCaption = text
                    }
                }
            }
        }

        return ReelIdentity(
            creator = collector.creator!!,
            caption = bestCaption
        )
    }

    private class NodeCollector {
        var isOverlayOpen = false
        var sawReelSurface = false
        var creator: String? = null
        val captionCandidates = mutableListOf<String>()
    }

    private fun collectNodes(node: AccessibilityNodeInfo, collector: NodeCollector) {
        if (collector.isOverlayOpen) return // short-circuit

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val resId = node.viewIdResourceName?.lowercase()

        // Overlay detection: Structural + Keyword fallback
        // E.g., bottom sheets often have specific resource names or common descriptions.
        if (resId != null && (resId.contains("bottom_sheet") || resId.contains("modal") || resId.contains("drawer"))) {
            collector.isOverlayOpen = true
            return
        }
        val candidate = text ?: desc
        if (candidate != null) {
            val lower = candidate.lowercase()
            if (lower == "add a comment..." || lower == "share to..." || lower == "reply" || lower == "type a message...") {
                collector.isOverlayOpen = true
                return
            }

            // Check for Reel Surface / Creator
            if (collector.creator == null && desc != null) {
                val match = REEL_SURFACE_REGEX.find(desc)
                if (match != null) {
                    collector.sawReelSurface = true
                    collector.creator = match.groupValues[1]
                }
            }

            if (text != null) {
                collector.captionCandidates.add(text)
            }
            if (desc != null && desc != text) {
                collector.captionCandidates.add(desc)
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                try {
                    collectNodes(child, collector)
                } finally {
                    child.recycle()
                }
            }
        }
    }

    /**
     * Filters out dynamic counters, buttons, navigation, and other UI chrome.
     */
    private fun isDynamicOrChrome(text: String): Boolean {
        if (text.all { it.isDigit() || it == ',' || it == '.' || it == ':' || it == ' ' }) return true

        val lower = text.lowercase().trim()

        if (lower.matches(Regex("""^\d[\d,.]*[kmb]?\s*(likes?|views?|comments?|shares?|plays?).*"""))) return true
        if (lower.matches(Regex("""^\d+\s*(hr|hours?|min|minutes?|sec|seconds?|h|m|s|d|w)\s*(ago)?.*"""))) return true

        val chromeSet = setOf(
            "liked", "following", "follow", "loading", "buffering", "sending",
            "like", "comment", "share", "save", "remix", "music", "audio",
            "home", "search", "reels", "profile", "messages", "more", "options",
            "back", "close", "done", "cancel", "post"
        )
        if (lower in chromeSet) return true

        // Accessibility hints
        if (lower.contains("double tap to play") || lower.contains("button") || lower.contains("swipe")) return true

        return false
    }

    private fun printStats() {
        Log.d(TAG, """
            ========== ReelDetector Stats ==========
            Accessibility events      : $statsEvents
            Skipped (Not Reels)       : $statsSkippedNotReels
            Skipped (Overlay)         : $statsSkippedOverlay
            Skipped (No Creator)      : $statsSkippedNoCreator
            Identities built          : $statsIdentitiesBuilt
            Pending expired           : $statsPendingExpired
            Pending identity mismatch : $statsPendingIdentityMismatch
            Confirmed reels           : $statsConfirmedReels
            Rejected identities       : $statsRejectedIdentities
            ========================================
        """.trimIndent())
    }

    // ── Development logging ───────────────────────────────────────────────

    private fun logNodeTree(node: AccessibilityNodeInfo, depth: Int) {
        val indent = "  ".repeat(depth)
        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()
        val id = node.viewIdResourceName

        if (!text.isNullOrBlank() || !desc.isNullOrBlank() || !id.isNullOrBlank()) {
            Log.d("NodeTree", "$indent id=$id text=$text desc=$desc")
        }

        for (i in 0 until node.childCount) {
            node.getChild(i)?.let {
                logNodeTree(it, depth + 1)
                it.recycle()
            }
        }
    }
}
