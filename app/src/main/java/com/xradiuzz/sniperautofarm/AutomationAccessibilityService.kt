package com.xradiuzz.sniperautofarm

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * User-controlled screen-tap helper.
 * It never reads Roblox memory or game data. The user configures one screen
 * point and must explicitly press Start in the floating panel.
 */
class AutomationAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var statusView: TextView? = null
    @Volatile private var running = false

    private val tapLoop = object : Runnable {
        override fun run() {
            if (!running) return
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val x = prefs.getInt(KEY_X, 500).coerceAtLeast(0)
            val y = prefs.getInt(KEY_Y, 500).coerceAtLeast(0)
            val interval = prefs.getLong(KEY_INTERVAL, 1800L).coerceIn(800L, 10000L)
            val path = Path().apply {
                moveTo(x.toFloat(), y.toFloat())
                lineTo(x.toFloat(), y.toFloat())
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
                .build()
            dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (running) handler.postDelayed(this@objectRunnable(), interval)
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (running) handler.postDelayed(this@objectRunnable(), interval)
                }
                private fun this@objectRunnable(): Runnable = tapLoop
            }, null)
            statusView?.text = "RUNNING • tap $x, $y"
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showPanel()
    }

    private fun showPanel() {
        if (panel != null) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            setBackgroundColor(0xEE20242C.toInt())
        }
        root.addView(TextView(this).apply {
            text = "SNIPER AUTOFARM"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
        })
        statusView = TextView(this).apply {
            text = "STOPPED"
            textSize = 12f
            setTextColor(0xFFB8C2D1.toInt())
        }
        root.addView(statusView)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "START"
            setOnClickListener { startTapping() }
        })
        buttons.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener { stopTapping() }
        })
        buttons.addView(Button(this).apply {
            text = "HIDE"
            setOnClickListener { removePanel() }
        })
        root.addView(buttons)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 160
        }
        panel = root
        windowManager?.addView(root, params)
    }

    private fun startTapping() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val interval = prefs.getLong(KEY_INTERVAL, 1800L).coerceIn(800L, 10000L)
        if (!running) {
            running = true
            statusView?.text = "RUNNING"
            handler.removeCallbacks(tapLoop)
            handler.post(tapLoop)
        }
    }

    private fun stopTapping() {
        running = false
        handler.removeCallbacks(tapLoop)
        statusView?.text = "STOPPED"
    }

    private fun removePanel() {
        stopTapping()
        panel?.let { windowManager?.removeView(it) }
        panel = null
        statusView = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        stopTapping()
    }

    override fun onDestroy() {
        stopTapping()
        removePanel()
        isConnected = false
        super.onDestroy()
    }

    companion object {
        const val PREFS = "autofarm_settings"
        const val KEY_X = "tap_x"
        const val KEY_Y = "tap_y"
        const val KEY_INTERVAL = "tap_interval"
        @Volatile var isConnected: Boolean = false
            private set
    }
}
