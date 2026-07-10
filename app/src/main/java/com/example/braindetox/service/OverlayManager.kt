package com.example.braindetox.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.util.Log
import android.os.Handler
import android.os.Looper

class OverlayManager(private val context: Context) {
    companion object {
        private const val TAG = "OverlayDebug"
    }
    private var windowManager: WindowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    private var textView: TextView? = null
    
    private var isShowing = false

    private val mainHandler = Handler(Looper.getMainLooper())

    fun showOrUpdate(text: String) {
        if (!android.provider.Settings.canDrawOverlays(context)) return

        mainHandler.post {
            if (!isShowing) {
                val layoutParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) 
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY 
                    else 
                        WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or 
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 100 // Slight offset from top
                }

                val container = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setBackgroundColor(Color.parseColor("#80000000")) // Semi-transparent black
                    setPadding(32, 16, 32, 16)
                }

                textView = TextView(context).apply {
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    this.text = "🧸 $text"
                }

                container.addView(textView)
                overlayView = container

                try {
                    Log.d(TAG, "Attempting to add overlay view")
                    windowManager.addView(overlayView, layoutParams)
                    Log.d(TAG, "Overlay view added successfully")
                    isShowing = true
                } catch (e: Exception) {
                    Log.e(TAG, "Exception adding overlay view", e)
                }
            } else {
                Log.d(TAG, "Overlay already showing, updating text: $text")
                textView?.text = "🧸 $text"
            }
        }
    }

    fun hide() {
        mainHandler.post {
            if (isShowing && overlayView != null) {
                try {
                    Log.d(TAG, "Attempting to remove overlay view")
                    windowManager.removeView(overlayView)
                    Log.d(TAG, "Overlay view removed successfully")
                } catch (e: Exception) {
                    Log.e(TAG, "Exception removing overlay view", e)
                }
                overlayView = null
                textView = null
                isShowing = false
            }
        }
    }
}
