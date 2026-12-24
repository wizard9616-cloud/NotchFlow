package com.notchflow.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private val smsPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "SMS OTP permission enabled" else "SMS permission not granted",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 48, 40, 32)
        }

        val title = TextView(this).apply {
            text = "NotchFlow"
            textSize = 28f
        }
        val subtitle = TextView(this).apply {
            text = "Dynamic notification bar"
            textSize = 16f
            setPadding(0, 12, 0, 28)
        }

        layout.addView(title)
        layout.addView(subtitle)

        layout.addView(makeButton("Enable notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        layout.addView(makeButton("Allow display over other apps") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Overlay permission already allowed", Toast.LENGTH_SHORT).show()
            }
        })

        layout.addView(makeButton("Enable SMS OTP detection") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                smsPermission.launch(Manifest.permission.RECEIVE_SMS)
            }
        })

        layout.addView(makeButton("Start Dynamic Notch") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Allow overlay permission first", Toast.LENGTH_LONG).show()
                return@makeButton
            }
            val intent = Intent(this, NotchOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        })

        layout.addView(makeButton("Stop Dynamic Notch") {
            stopService(Intent(this, NotchOverlayService::class.java))
        })

        setContentView(layout)
    }

    private fun makeButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
    }
}
