package com.xradiuzz.sniperautofarm

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.DisplayMetrics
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
 * User-controlled screen-tap helper. It only taps user-configured screen
 * coordinates; it does not inspect Roblox memory or game state.
 */
class AutomationAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var miniButton: Button? = null
    private var statusView: TextView? = null
    private var trainingButton: Button? = null
    @Volatile private var running = false
    @Volatile private var trainingEnabled = false

    private val tapLoop: Runnable = object : Runnable {
        override fun run() {
            if (!running) return
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val x = prefs.getInt(KEY_X, 500).coerceAtLeast(0)
            val y = prefs.getInt(KEY_Y, 500).coerceAtLeast(0)
            val interval = prefs.getLong(KEY_INTERVAL, 1800L).coerceIn(800L, 10000L)
            performTap(x, y) {
                if (running) handler.postDelayed(tapLoop, interval)
            }
            statusView?.text = "FARM RUNNING • $x, $y"
        }
    }

    private val trainingLoop: Runnable = object : Runnable {
        override fun run() {
            if (!trainingEnabled) return
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val x = prefs.getInt(KEY_TRAIN_X, 500).coerceAtLeast(0)
            val y = prefs.getInt(KEY_TRAIN_Y, 800).coerceAtLeast(0)
            val intervalMs = prefs.getInt(KEY_TRAIN_INTERVAL_MIN, 10).coerceIn(1, 1440) * 60_000L

            statusView?.text = "MOVING TO TRAINING ZONE"
            moveToTrainingZone {
                if (trainingEnabled) {
                    statusView?.text = "TRAINING ZONE • movement complete"
                    handler.postDelayed(trainingLoop, intervalMs)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        activeService = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showPanel()
    }

    private fun showPanel() {
        if (panel != null) return
        miniButton?.let { windowManager?.removeView(it) }
        miniButton = null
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

        val farmButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        farmButtons.addView(Button(this).apply {
            text = "START"
            setOnClickListener { startTapping() }
        })
        farmButtons.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener { stopTapping() }
        })
        root.addView(farmButtons)

        trainingButton = Button(this).apply {
            text = "TRAINING: OFF"
            setOnClickListener { toggleTraining() }
        }
        root.addView(trainingButton)
        root.addView(Button(this).apply {
            text = "MINIMIZE"
            setOnClickListener { minimizePanel() }
        })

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

    private fun performTap(x: Int, y: Int, onFinished: () -> Unit): Boolean {
        val path = Path().apply {
            moveTo(x.toFloat(), y.toFloat())
            lineTo(x.toFloat(), y.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onFinished()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                onFinished()
            }
        }, null)
        if (!accepted) {
            handler.postDelayed({ if (running || trainingEnabled) onFinished() }, 500L)
        }
        return accepted
    }

    private fun moveToTrainingZone(onFinished: () -> Unit) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val startX = (prefs.getFloat(KEY_JOY_X, 0.201f) * metrics.widthPixels).toInt()
        val startY = (prefs.getFloat(KEY_JOY_Y, 0.720f) * metrics.heightPixels).toInt()
        // Joystick-relative offsets, not absolute screen coordinates.
        val endX = startX + (prefs.getFloat(KEY_JOY_END_X, -0.065f) * metrics.widthPixels).toInt()
        val endY = startY + (prefs.getFloat(KEY_JOY_END_Y, 0.0f) * metrics.heightPixels).toInt()
        val duration = prefs.getInt(KEY_MOVE_DURATION_SEC, 3).coerceIn(1, 12) * 1000L
        val path = Path().apply { moveTo(startX.toFloat(), startY.toFloat()); lineTo(endX.toFloat(), endY.toFloat()) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, duration)).build()
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onFinished()
            override fun onCancelled(gestureDescription: GestureDescription?) = onFinished()
        }, null)
        if (!accepted) handler.postDelayed(onFinished, 700L)
    }

    private fun startTapping() {
        if (!running) {
            running = true
            statusView?.text = "FARM RUNNING"
            handler.removeCallbacks(tapLoop)
            handler.post(tapLoop)
        }
    }

    private fun stopTapping() {
        running = false
        handler.removeCallbacks(tapLoop)
        if (!trainingEnabled) statusView?.text = "STOPPED"
        else statusView?.text = "TRAINING ACTIVE"
    }

    private fun toggleTraining() {
        trainingEnabled = !trainingEnabled
        trainingButton?.text = if (trainingEnabled) "TRAINING: ON" else "TRAINING: OFF"
        handler.removeCallbacks(trainingLoop)
        if (trainingEnabled) {
            val minutes = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(KEY_TRAIN_INTERVAL_MIN, 10).coerceIn(1, 1440)
            statusView?.text = "TRAINING ON • first tap in $minutes min"
            handler.postDelayed(trainingLoop, minutes * 60_000L)
        } else {
            statusView?.text = if (running) "FARM RUNNING" else "STOPPED"
        }
    }

    private fun minimizePanel() {
        panel?.let { windowManager?.removeView(it) }
        panel = null
        statusView = null
        trainingButton = null
        if (miniButton == null) {
            miniButton = Button(this).apply {
                text = "AF"
                textSize = 12f
                setOnClickListener { showPanel() }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = 20
                y = 160
            }
            windowManager?.addView(miniButton, params)
        }
    }

    private fun removePanel() {
        stopTapping()
        trainingEnabled = false
        handler.removeCallbacks(trainingLoop)
        trainingButton?.text = "TRAINING: OFF"
        panel?.let { windowManager?.removeView(it) }
        panel = null
        miniButton?.let { windowManager?.removeView(it) }
        miniButton = null
        statusView = null
        trainingButton = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        stopTapping()
        trainingEnabled = false
        handler.removeCallbacks(trainingLoop)
    }

    override fun onDestroy() {
        removePanel()
        isConnected = false
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    companion object {
        const val PREFS = "autofarm_settings"
        const val KEY_X = "tap_x"
        const val KEY_Y = "tap_y"
        const val KEY_INTERVAL = "tap_interval"
        const val KEY_TRAIN_X = "train_x"
        const val KEY_TRAIN_Y = "train_y"
        const val KEY_TRAIN_INTERVAL_MIN = "train_interval_min"
        const val KEY_JOY_X = "joy_x_fraction"
        const val KEY_JOY_Y = "joy_y_fraction"
        const val KEY_JOY_END_X = "joy_end_x_fraction"
        const val KEY_JOY_END_Y = "joy_end_y_fraction"
        const val KEY_MOVE_DURATION_SEC = "move_duration_sec"
        @Volatile private var activeService: AutomationAccessibilityService? = null
        @Volatile var isConnected: Boolean = false
            private set

        fun tapScreenPoint(x: Int, y: Int): Boolean {
            val service = activeService ?: return false
            return service.performTap(x, y) {}
        }
    }
}
