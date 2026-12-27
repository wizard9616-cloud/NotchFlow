package com.notchflow.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale

class NotchOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var audioManager: AudioManager
    private var notchView: LinearLayout? = null
    private var panel: LinearLayout? = null
    private var batteryText: TextView? = null
    private var chargingText: TextView? = null
    private var notificationText: TextView? = null
    private var expanded = false
    private var receiverRegistered = false
    private var isCharging = false
    private var chargingStartedAt = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateChargingTimer()
            handler.postDelayed(this, 1000L)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) updateBattery(intent)
        }
    }

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                NotchNotificationListener.ACTION_NOTIFICATION_UPDATE -> {
                    val title = intent.getStringExtra(NotchNotificationListener.EXTRA_TITLE).orEmpty()
                    val body = intent.getStringExtra(NotchNotificationListener.EXTRA_TEXT).orEmpty()
                    notificationText?.text = listOf(title, body).filter { it.isNotBlank() }
                        .joinToString("\n").ifBlank { "New notification" }
                }
                NotchNotificationListener.ACTION_NOTIFICATION_REMOVED -> {
                    notificationText?.text = "No recent notifications"
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildForegroundNotification())
        registerReceivers()
        if (Settings.canDrawOverlays(this)) createNotch()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (notchView == null && Settings.canDrawOverlays(this)) createNotch()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "NotchFlow overlay", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("NotchFlow is running")
                .setContentText("Dynamic notification display is active")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("NotchFlow is running")
                .setContentText("Dynamic notification display is active")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build()
        }
    }

    private fun registerReceivers() {
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = registerReceiver(batteryReceiver, batteryFilter)
        receiverRegistered = true
        sticky?.let { updateBattery(it) }

        val notificationFilter = IntentFilter().apply {
            addAction(NotchNotificationListener.ACTION_NOTIFICATION_UPDATE)
            addAction(NotchNotificationListener.ACTION_NOTIFICATION_REMOVED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(notificationReceiver, notificationFilter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(notificationReceiver, notificationFilter)
        }
    }

    private fun createNotch() {
        if (notchView != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = rounded(Color.BLACK, 34)
            elevation = dp(8).toFloat()
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        batteryText = makeText("Battery --%", 12, Color.WHITE, true)
        chargingText = makeText("", 11, Color.rgb(80, 220, 140), false)
        topRow.addView(batteryText)
        topRow.addView(space(dp(10)))
        topRow.addView(chargingText)
        root.addView(topRow)

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }
        val divider = View(this).apply { setBackgroundColor(Color.DKGRAY) }
        panel?.addView(divider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ))

        notificationText = makeText("No recent notifications", 12, Color.WHITE, false).apply {
            setPadding(0, dp(9), 0, dp(8))
        }
        panel?.addView(notificationText)

        panel?.addView(makeText("Media volume", 11, Color.LTGRAY, false))
        val volume = SeekBar(this).apply {
            max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            progress = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        panel?.addView(volume)
        root.addView(panel)

        root.setOnClickListener {
            expanded = !expanded
            panel?.visibility = if (expanded) View.VISIBLE else View.GONE
            updateWindowSize()
        }

        val params = WindowManager.LayoutParams(
            dp(190),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(4)
        }

        notchView = root
        try {
            windowManager.addView(root, params)
        } catch (_: Exception) {
            notchView = null
        }
    }

    private fun updateWindowSize() {
        val view = notchView ?: return
        try {
            val params = view.layoutParams as WindowManager.LayoutParams
            params.width = if (expanded) dp(290) else dp(190)
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) { }
    }

    private fun updateBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) level * 100 / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        if (charging && !isCharging) chargingStartedAt = System.currentTimeMillis()
        if (!charging) chargingStartedAt = 0L
        isCharging = charging
        batteryText?.text = if (percent >= 0) "Battery $percent%" else "Battery --%"
        updateChargingTimer()
    }

    private fun updateChargingTimer() {
        if (!isCharging || chargingStartedAt == 0L) {
            chargingText?.text = ""
            return
        }
        val elapsed = ((System.currentTimeMillis() - chargingStartedAt) / 1000L).coerceAtLeast(0)
        val hours = elapsed / 3600
        val minutes = (elapsed % 3600) / 60
        val seconds = elapsed % 60
        chargingText?.text = String.format(
            Locale.getDefault(), "⚡ %02d:%02d:%02d", hours, minutes, seconds
        )
    }

    private fun makeText(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
        }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun space(width: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(width, 1)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        if (receiverRegistered) {
            try { unregisterReceiver(batteryReceiver) } catch (_: Exception) { }
            receiverRegistered = false
        }
        try { unregisterReceiver(notificationReceiver) } catch (_: Exception) { }
        notchView?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        notchView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "notchflow_overlay"
        private const val NOTIFICATION_ID = 801
    }
}
