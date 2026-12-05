package com.xradiuzz.sniperautofarm

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 56, 48, 48)
        }
        root.addView(TextView(this).apply {
            text = "SNIPER AUTOFARM"
            textSize = 24f
        })
        root.addView(TextView(this).apply {
            text = "Mobile companion • Prototype 0.1.0"
            textSize = 14f
        })
        root.addView(Button(this).apply {
            text = "Open Accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Check service status"
            setOnClickListener {
                val component = ComponentName(this@MainActivity, AutomationAccessibilityService::class.java)
                val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                    ?.contains(component.flattenToString()) == true
                status.text = if (enabled) "Accessibility service: enabled" else "Accessibility service: disabled"
            }
        })
        status = TextView(this).apply {
            text = "Accessibility service: not checked"
            textSize = 14f
        }
        root.addView(status)
        setContentView(root)
    }

    private lateinit var status: TextView
}
