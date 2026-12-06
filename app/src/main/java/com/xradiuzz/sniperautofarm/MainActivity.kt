package com.xradiuzz.sniperautofarm

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var xInput: EditText
    private lateinit var yInput: EditText
    private lateinit var intervalInput: EditText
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
            text = "Android companion • Prototype 0.2.0"
            textSize = 14f
        })
        root.addView(TextView(this).apply {
            text = "Настройка точки нажатия"
            textSize = 18f
            setPadding(0, 28, 0, 8)
        })

        xInput = numberField("X coordinate", prefs.getInt(AutomationAccessibilityService.KEY_X, 500).toString())
        yInput = numberField("Y coordinate", prefs.getInt(AutomationAccessibilityService.KEY_Y, 500).toString())
        intervalInput = numberField("Interval (ms), min 800", prefs.getLong(AutomationAccessibilityService.KEY_INTERVAL, 1800L).toString())
        root.addView(xInput)
        root.addView(yInput)
        root.addView(intervalInput)

        root.addView(TextView(this).apply {
            text = "Укажи координаты кнопки выстрела в пикселях. Интервал ограничен диапазоном 800–10000 мс. Сначала проверь точку в игре вручную."
            textSize = 13f
            setPadding(0, 12, 0, 16)
        })

        root.addView(Button(this).apply {
            text = "Save settings"
            setOnClickListener {
                val x = xInput.text.toString().toIntOrNull()?.coerceIn(0, 10000) ?: 500
                val y = yInput.text.toString().toIntOrNull()?.coerceIn(0, 10000) ?: 500
                val interval = intervalInput.text.toString().toLongOrNull()?.coerceIn(800L, 10000L) ?: 1800L
                prefs.edit()
                    .putInt(AutomationAccessibilityService.KEY_X, x)
                    .putInt(AutomationAccessibilityService.KEY_Y, y)
                    .putLong(AutomationAccessibilityService.KEY_INTERVAL, interval)
                    .apply()
                status.text = "Saved: ($x, $y) • $interval ms"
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

    private fun numberField(hintText: String, value: String): EditText =
        EditText(this).apply {
            hint = hintText
            setText(value)
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 16f
        }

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
