package com.example.braindetox.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.block.BlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BlockAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastBlockedPackage: String? = null
    private var lastBlockTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == applicationContext.packageName) return

        scope.launch {
            val repo = BrainDetoxApplication.instance.repository
            if (repo.shouldBlock(packageName)) {
                val now = System.currentTimeMillis()
                if (packageName == lastBlockedPackage && now - lastBlockTime < 2_000) return@launch
                lastBlockedPackage = packageName
                lastBlockTime = now
                BlockActivity.showBlockingScreen(this@BlockAccessibilityService, packageName)
            }
        }
    }

    override fun onInterrupt() = Unit
}
