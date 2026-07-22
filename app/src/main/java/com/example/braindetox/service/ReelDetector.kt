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
 * Reel detection via confidence-scored content snapshots with two-phase confirmation.
 *
 * ## Architecture
 *
 * 1. Accessibility events are **scheduling triggers only** — never the source of truth.
 *    Both TYPE_WINDOW_CONTENT_CHANGED and TYPE_VIEW_SCROLLED are accepted as triggers
 *    because neither alone is reliable (v1 and v2 failures documented in commit history).
 *
 * 2. A **trailing debounce** ([DEBOUNCE_MS]) ensures the accessibility tree is traversed
 *    only once per UI stabilization, not once per raw event (a single swipe can generate
 *    20-60 events).
 *
 * 3. After debounce, [rootInActiveWindow] is read and traversed **once** to build a
 *    [ReelSnapshot] capturing the identity of the currently visible reel.
 *
 * 4. The snapshot is scored via [ReelSnapshot.confidence]. Below [CONFIDENCE_THRESHOLD]
 *    it is rejected. There is no separate `isUsable()` gate.
 *
 * 5. **Two-phase confirmation**: a snapshot must match [pendingSnapshot] (proving the UI
 *    has stabilized) AND differ from [lastAcceptedSnapshot] (proving a new reel) before
 *    the counter increments. This deliberately adds ~2x debounce latency — an intentional
 *    accuracy/latency tradeoff, not a bug.
 *
 * ## Identity Fields
 *
 * - **primaryIdentity**: Creator/username. Detected via @-prefix patterns and resource ID
 *   hints containing "user"/"author"/"creator". Worth 3 confidence points.
 * - **secondaryIdentity**: Caption or audio label. Detected via resource ID hints
 *   ("audio"/"music"/"caption") or longer text (>30 chars). Worth 1 confidence point.
 * - **stableIdentity**: hashCode() of all visible non-dynamic text, sorted for
 *   order-independence. Catch-all fingerprint. Worth 2 confidence points.
 *
 * A snapshot with only stableIdentity (confidence = 2) is accepted. This is intentional —
 * if Instagram obfuscates all resource IDs, the text hash alone is sufficient.
 *
 * ## Fallback Strategy
 *
 * If Instagram changes its UI such that all identity fields return null/blank, the detector
 * will log rejection decisions with the full node tree, making it possible to identify
 * which fields stopped populating and adapt the extraction logic.
 *
 * ## Rapid Scrolling Tradeoff
 *
 * During extremely rapid scrolling, the two-phase confirmation may miss some transitions
 * because the UI never stabilizes long enough for two consecutive identical snapshots.
 * This is a deliberate accuracy tradeoff: preferring zero false positives over perfect
 * recall during unrealistically fast scrolling.
 *
 * @param accessibilityService The parent service, used to read [rootInActiveWindow].
 *
 * Instagram version tested: [to be documented after first tree inspection]
 */
class ReelDetector(
    private val accessibilityService: AccessibilityService
) {
    companion object {
        private const val TAG = "ReelDetector"

        // --- Tuning constants (centralized, no magic numbers) ---

        /** Minimum confidence score to accept a snapshot. A hash-only snapshot scores 2. */
        private const val CONFIDENCE_THRESHOLD = 2

        /** Trailing debounce window. Events within this window reset the timer. */
        private const val DEBOUNCE_MS = 350L

        /** Maximum age of a pending snapshot before it is considered stale and replaced. */
        private const val PENDING_TIMEOUT_MS = 3000L

        /**
         * Enable full accessibility tree logging. Set to true during development to
         * inspect which fields Instagram exposes. Set to false in production to avoid
         * excessive log volume.
         */
        private const val LOG_FULL_TREE = true
    }

    // ── Data classes ──────────────────────────────────────────────────────

    /**
     * Captures the identity of the currently visible reel.
     *
     * Field names are intentionally generic — the extraction logic determines what
     * populates each field based on what Instagram actually exposes in the
     * accessibility tree.
     */
    data class ReelSnapshot(
        val primaryIdentity: String?,
        val secondaryIdentity: String?,
        val stableIdentity: Any?
    ) {
        /**
         * Single confidence gate. No separate isUsable() function.
         *
         * Weights:
         * - primaryIdentity (creator/username): +3
         * - stableIdentity (text hash): +2
         * - secondaryIdentity (caption/audio): +1
         */
        fun confidence(): Int {
            var score = 0
            if (!primaryIdentity.isNullOrBlank()) score += 3
            if (stableIdentity != null) score += 2
            if (!secondaryIdentity.isNullOrBlank()) score += 1
            return score
        }
    }

    /** Snapshot with capture timestamp for expiration logic. */
    data class TimestampedSnapshot(
        val snapshot: ReelSnapshot,
        val capturedAt: Long
    )

    // ── State ─────────────────────────────────────────────────────────────

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    /** First phase: snapshot awaiting confirmation by a second identical snapshot. */
    private var pendingSnapshot: TimestampedSnapshot? = null

    /** Last confirmed reel. New snapshots are compared against this to detect transitions. */
    private var lastAcceptedSnapshot: ReelSnapshot? = null

    private val debounceRunnable = Runnable { onDebounceExpired() }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Called by [BlockAccessibilityService] for every Instagram accessibility event.
     *
     * Events are scheduling triggers only. The actual detection happens in
     * [onDebounceExpired] after the event stream goes quiet.
     */
    fun onAccessibilityEvent(event: AccessibilityEvent) {
        val eventType = event.eventType

        // Accept events that could indicate the visible UI changed.
        // Both are needed: TYPE_VIEW_SCROLLED alone produced zero counts (v2),
        // TYPE_WINDOW_CONTENT_CHANGED alone overcounted (v1).
        // Together they cast a broad trigger net — the snapshot comparison,
        // not the event type, determines whether a reel actually changed.
        if (eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        // Reset and restart the trailing debounce timer
        mainHandler.removeCallbacks(debounceRunnable)
        mainHandler.postDelayed(debounceRunnable, DEBOUNCE_MS)
    }

    /**
     * Reset both snapshot slots atomically.
     *
     * Called when leaving Instagram or leaving the Reels surface. Both slots
     * are always cleared together — a stale [pendingSnapshot] left from a
     * partial debounce cycle could cause confusing behavior if compared against
     * a freshly-reset [lastAcceptedSnapshot].
     */
    fun reset() {
        mainHandler.removeCallbacks(debounceRunnable)
        pendingSnapshot = null
        lastAcceptedSnapshot = null
        Log.d(TAG, "Reset: cleared pendingSnapshot and lastAcceptedSnapshot")
    }

    // ── Debounce handler ──────────────────────────────────────────────────

    /**
     * Debounce expired — the event stream has gone quiet, so the UI is
     * presumed stable. Read [rootInActiveWindow] NOW (never when the event
     * first arrives) and traverse the tree once.
     */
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

            // Single traversal builds the snapshot
            val snapshot = buildSnapshot(root)
            val confidence = snapshot.confidence()

            Log.d(TAG, buildString {
                appendLine("Snapshot")
                appendLine("  Primary Identity: ${snapshot.primaryIdentity}")
                appendLine("  Secondary Identity: ${snapshot.secondaryIdentity}")
                appendLine("  Stable Identity: ${snapshot.stableIdentity}")
                append("  Confidence: $confidence")
            })

            processSnapshot(snapshot)
        } finally {
            root.recycle()
        }
    }

    // ── Two-phase confirmation ────────────────────────────────────────────

    private fun processSnapshot(snapshot: ReelSnapshot) {
        val confidence = snapshot.confidence()

        // Single confidence gate — no separate isUsable() check
        if (confidence < CONFIDENCE_THRESHOLD) {
            Log.d(TAG, "Decision: Rejected (confidence $confidence < threshold $CONFIDENCE_THRESHOLD)")
            return
        }

        val now = System.currentTimeMillis()
        val currentPending = pendingSnapshot

        // Phase 1: No pending snapshot — store this one and wait for confirmation
        if (currentPending == null) {
            pendingSnapshot = TimestampedSnapshot(snapshot, now)
            Log.d(TAG, "Decision: Pending (first snapshot stored, awaiting confirmation)")
            return
        }

        // Pending has expired — replace it
        if (now - currentPending.capturedAt > PENDING_TIMEOUT_MS) {
            pendingSnapshot = TimestampedSnapshot(snapshot, now)
            Log.d(TAG, "Decision: Pending replaced (previous pending expired after ${PENDING_TIMEOUT_MS}ms)")
            return
        }

        // Phase 2: Compare current snapshot to pending
        if (snapshot != currentPending.snapshot) {
            // UI still settling — current becomes the new pending
            pendingSnapshot = TimestampedSnapshot(snapshot, now)
            Log.d(TAG, "Decision: Pending replaced (snapshot differs from pending — UI still settling)")
            return
        }

        // Current matches pending — UI has stabilized on this content.
        // Now compare to last accepted to determine if it's actually a new reel.
        if (snapshot == lastAcceptedSnapshot) {
            pendingSnapshot = null
            Log.d(TAG, "Decision: No Change (stabilized snapshot matches lastAccepted)")
            return
        }

        // Different from last accepted — genuine new reel confirmed
        lastAcceptedSnapshot = snapshot
        pendingSnapshot = null
        Log.d(TAG, "Decision: Incremented (new reel confirmed)")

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

    // ── Snapshot extraction (single traversal) ────────────────────────────

    /**
     * Build a [ReelSnapshot] from a single traversal of the accessibility tree.
     *
     * The traversal collects three categories of information simultaneously:
     * 1. **primaryIdentity** — creator/username, identified by @-prefix patterns
     *    or resource ID hints ("user", "author", "creator").
     * 2. **secondaryIdentity** — caption or audio label, identified by resource ID
     *    hints ("audio", "music", "caption") or longer text content (>30 chars).
     * 3. **stableIdentity** — hashCode() of all visible non-dynamic text, sorted
     *    and deduplicated for order-independence.
     *
     * Dynamic content (like counts, timestamps, view counts, loading indicators)
     * is filtered out to prevent the stableIdentity from changing while the user
     * remains on the same reel.
     */
    private fun buildSnapshot(root: AccessibilityNodeInfo): ReelSnapshot {
        val allTexts = mutableSetOf<String>()
        val collector = IdentityCollector()

        collectIdentity(root, allTexts, collector)

        // stableIdentity: lightweight hash of all visible non-dynamic text,
        // sorted for order-independence. hashCode() is sufficient — no need
        // for cryptographic hashing in a frequently-executed path.
        val stableIdentity: Int? = if (allTexts.isNotEmpty()) {
            allTexts.sorted().joinToString("|").hashCode()
        } else {
            null
        }

        return ReelSnapshot(
            primaryIdentity = collector.bestPrimary,
            secondaryIdentity = collector.bestSecondary,
            stableIdentity = stableIdentity
        )
    }

    /**
     * Accumulates identity signals during tree traversal.
     * Mutable container passed through the recursive walk.
     */
    private class IdentityCollector {
        var bestPrimary: String? = null
        var bestSecondary: String? = null
    }

    /**
     * Recursive single-pass tree traversal. Collects identity signals and all
     * visible text in one walk — the tree is never traversed a second time.
     */
    private fun collectIdentity(
        node: AccessibilityNodeInfo,
        allTexts: MutableSet<String>,
        collector: IdentityCollector
    ) {
        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val resId = node.viewIdResourceName

        // ── Collect non-dynamic text for stableIdentity hash ──
        if (!text.isNullOrBlank() && !isDynamicContent(text)) {
            allTexts.add(text)
        }
        if (!desc.isNullOrBlank() && !isDynamicContent(desc)) {
            allTexts.add(desc)
        }

        // ── Heuristics for primaryIdentity (creator/username) ──
        if (collector.bestPrimary == null) {
            val candidate = text ?: desc
            if (candidate != null) {
                // @username pattern: starts with @, no spaces, reasonable length
                if (candidate.startsWith("@") &&
                    candidate.length in 2..40 &&
                    !candidate.contains(" ")
                ) {
                    collector.bestPrimary = candidate
                }
                // Resource ID hint (may be obfuscated in future Instagram versions)
                if (resId != null && collector.bestPrimary == null) {
                    val resLower = resId.lowercase()
                    if (resLower.contains("user") ||
                        resLower.contains("author") ||
                        resLower.contains("creator")
                    ) {
                        collector.bestPrimary = candidate
                    }
                }
            }
        }

        // ── Heuristics for secondaryIdentity (caption/audio) ──
        if (collector.bestSecondary == null) {
            val candidate = text ?: desc
            if (candidate != null) {
                // Audio/music label via resource ID hint
                if (resId != null) {
                    val resLower = resId.lowercase()
                    if (resLower.contains("audio") ||
                        resLower.contains("music") ||
                        resLower.contains("sound")
                    ) {
                        collector.bestSecondary = candidate
                    }
                }
                // Caption heuristic: longer text that isn't a username
                if (collector.bestSecondary == null &&
                    candidate.length > 30 &&
                    !candidate.startsWith("@")
                ) {
                    collector.bestSecondary = candidate
                }
            }
        }

        // ── Recurse into children ──
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                try {
                    collectIdentity(child, allTexts, collector)
                } finally {
                    child.recycle()
                }
            }
        }
    }

    /**
     * Returns true for content that changes continuously while remaining on the
     * same reel. This content must be excluded from [stableIdentity] to prevent
     * false snapshot differences.
     *
     * Filters: like counts, comment counts, view counts, timestamps,
     * progress indicators, loading text, playback state labels.
     */
    private fun isDynamicContent(text: String): Boolean {
        // Pure numeric / time-formatted strings (counters, timestamps)
        if (text.all { it.isDigit() || it == ',' || it == '.' || it == ':' || it == ' ' }) return true

        val lower = text.lowercase().trim()

        // Engagement metrics: "1,234 likes", "5.2K views", "42 comments", etc.
        if (lower.matches(Regex("""^\d[\d,.]*[kmb]?\s*(likes?|views?|comments?|shares?|plays?).*"""))) return true

        // Relative timestamps: "2h ago", "3 min ago", "1d", etc.
        if (lower.matches(Regex("""^\d+\s*(hr|hours?|min|minutes?|sec|seconds?|h|m|s|d|w)\s*(ago)?.*"""))) return true

        // State labels that change with interaction
        if (lower in setOf("liked", "following", "follow", "loading", "buffering", "sending")) return true

        return false
    }

    // ── Development logging ───────────────────────────────────────────────

    /**
     * Log the complete accessibility node tree for development inspection.
     *
     * Used to determine which identity fields Instagram exposes. Output goes to
     * the "NodeTree" tag so it can be filtered independently from detection
     * decisions (which use "ReelDetector").
     */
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
