package com.xradiuzz.sniperautofarm

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.app.Activity.RESULT_OK
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequestCode = 4102
    private lateinit var fireXInput: EditText
    private lateinit var fireYInput: EditText
    private lateinit var fireIntervalInput: EditText
    private lateinit var trainingXInput: EditText
    private lateinit var trainingYInput: EditText
    private lateinit var trainingIntervalInput: EditText
    private lateinit var moveDurationInput: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(AutomationAccessibilityService.PREFS, MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 48, 42, 32)
        }
        root.addView(TextView(this).apply {
            text = "SNIPER AUTOFARM"
            textSize = 25f
            setTextColor(0xFF172033.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Android companion • Prototype 0.4.1"
            textSize = 14f
        })

        section(root, "Основной фарм")
        fireXInput = numberField("Fire X coordinate", prefs.getInt(AutomationAccessibilityService.KEY_X, 500).toString())
        fireYInput = numberField("Fire Y coordinate", prefs.getInt(AutomationAccessibilityService.KEY_Y, 500).toString())
        fireIntervalInput = numberField("Fire interval (ms), 800–10000", prefs.getLong(AutomationAccessibilityService.KEY_INTERVAL, 1800L).toString())
        root.addView(fireXInput)
        root.addView(fireYInput)
        root.addView(fireIntervalInput)

        section(root, "Периодическая автотренировка")
        trainingXInput = numberField("Training button X coordinate", prefs.getInt(AutomationAccessibilityService.KEY_TRAIN_X, 500).toString())
        trainingYInput = numberField("Training button Y coordinate", prefs.getInt(AutomationAccessibilityService.KEY_TRAIN_Y, 800).toString())
        trainingIntervalInput = numberField("Training interval (minutes), 1–1440", prefs.getInt(AutomationAccessibilityService.KEY_TRAIN_INTERVAL_MIN, 10).toString())
        root.addView(trainingXInput)
        root.addView(trainingYInput)
        root.addView(trainingIntervalInput)
        section(root, "Движение к тренировочной зоне")
        moveDurationInput = numberField("Joystick hold duration (seconds), 1–12", prefs.getInt(AutomationAccessibilityService.KEY_MOVE_DURATION_SEC, 3).toString())
        root.addView(moveDurationInput)
        root.addView(TextView(this).apply {
            text = "По скриншоту джойстик откалиброван примерно на X=0.201, Y=0.720 экрана. Автоматизация удерживает палец в центре джойстика и смещает его влево примерно на 6.5% ширины экрана. Это предварительная калибровка, проверь короткий проход."
            textSize = 13f
            setPadding(0, 8, 0, 16)
        })

        root.addView(Button(this).apply {
            text = "Save all settings"
            setOnClickListener {
                val fireX = fireXInput.intValue(500, 0, 10000)
                val fireY = fireYInput.intValue(500, 0, 10000)
                val fireInterval = fireIntervalInput.longValue(1800L, 800L, 10000L)
                val trainX = trainingXInput.intValue(500, 0, 10000)
                val trainY = trainingYInput.intValue(800, 0, 10000)
                val trainMinutes = trainingIntervalInput.intValue(10, 1, 1440)
                val moveDuration = moveDurationInput.intValue(3, 1, 12)
                prefs.edit()
                    .putInt(AutomationAccessibilityService.KEY_X, fireX)
                    .putInt(AutomationAccessibilityService.KEY_Y, fireY)
                    .putLong(AutomationAccessibilityService.KEY_INTERVAL, fireInterval)
                    .putInt(AutomationAccessibilityService.KEY_TRAIN_X, trainX)
                    .putInt(AutomationAccessibilityService.KEY_TRAIN_Y, trainY)
                    .putInt(AutomationAccessibilityService.KEY_TRAIN_INTERVAL_MIN, trainMinutes)
                    .putInt(AutomationAccessibilityService.KEY_MOVE_DURATION_SEC, moveDuration)
                    .apply()
                status.text = "Сохранено • фарм $fireInterval мс • тренировка каждые $trainMinutes мин • движение $moveDuration сек"
            }
        })
        root.addView(Button(this).apply {
            text = "Enable x2/x3 booster detection"
            setOnClickListener {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                @Suppress("DEPRECATION")
                startActivityForResult(manager.createScreenCaptureIntent(), captureRequestCode)
            }
        })
        root.addView(Button(this).apply {
            text = "Enable Accessibility service"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Check service status"
            setOnClickListener { refreshStatus() }
        })
        status = TextView(this).apply {
            text = "Service status: not checked"
            textSize = 14f
            setPadding(0, 18, 0, 0)
        }
        root.addView(status)
        setContentView(root)
    }

    @Deprecated("Use Activity Result APIs in a future update")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequestCode && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            startForegroundService(service)
            status.text = "Screen scan enabled: x2/x3 only; x50 is ignored."
        }
    }

    private fun section(root: LinearLayout, title: String) {
        root.addView(TextView(this).apply {
            text = title
            textSize = 18f
            setPadding(0, 24, 0, 8)
        })
    }

    private fun numberField(hintText: String, value: String): EditText =
        EditText(this).apply {
            hint = hintText
            setText(value)
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 16f
        }

    private fun EditText.intValue(fallback: Int, min: Int, max: Int): Int =
        text.toString().toIntOrNull()?.coerceIn(min, max) ?: fallback

    private fun EditText.longValue(fallback: Long, min: Long, max: Long): Long =
        text.toString().toLongOrNull()?.coerceIn(min, max) ?: fallback

    private fun refreshStatus() {
        val component = ComponentName(this, AutomationAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(component.flattenToString()) == true
        status.text = if (enabled) {
            "Accessibility service: enabled. Floating panel should appear."
        } else {
            "Accessibility service: disabled. Enable it in Android settings."
        }
    }
}
