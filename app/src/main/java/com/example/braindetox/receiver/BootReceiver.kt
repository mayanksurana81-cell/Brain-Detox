package com.example.braindetox.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.braindetox.service.AppMonitorService

/**
 * Restarts the monitoring service after device reboot so that usage
 * tracking and blocking continue without the user needing to manually
 * open the app.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d(TAG, "Boot completed — starting AppMonitorService")
            AppMonitorService.start(context)
        }
    }
}
