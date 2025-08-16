package com.example.kidtimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.app.NotificationCompat

class LockOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    private var activeScheduleKey: String? = null
    private var activeEndMs: Long = 0L

    private val CHANNEL_ID = "LockOverlayChannel"

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Khóa màn hình",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForeground(1002, createNotification())
        }

        val action = intent?.getStringExtra("action") ?: "SHOW"
        if (action == "HIDE") {
            stopSelf()
            return START_NOT_STICKY
        }

        activeScheduleKey = intent?.getStringExtra("schedule_key")
        activeEndMs = intent?.getLongExtra("end_ms", 0L) ?: 0L
        showOverlay()
        return START_NOT_STICKY
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("KidTimer")
            .setContentText("Khóa màn hình đang bật")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    private fun showOverlay() {
        if (overlayView != null) return

        if (!Settings.canDrawOverlays(this)) {
            // Không có quyền overlay, dừng dịch vụ để tránh crash
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val inflater = LayoutInflater.from(this)
        overlayView = inflater.inflate(R.layout.overlay_lock, null)

        val titleText = overlayView!!.findViewById<TextView>(R.id.lockTitle)
        titleText.text = "Thiết bị đang bị khóa theo lịch"

        val pinInput = overlayView!!.findViewById<EditText>(R.id.pinInput)
        val unlockBtn = overlayView!!.findViewById<Button>(R.id.unlockBtn)
        val infoText = overlayView!!.findViewById<TextView>(R.id.infoText)

        unlockBtn.setOnClickListener {
            val inputPin = pinInput.text?.toString() ?: ""
            val savedPin = getPin(this)
            if (savedPin.isNullOrEmpty() || inputPin == savedPin) {
                val prefs = getSharedPreferences("lock_state", Context.MODE_PRIVATE)
                val scheduleKey = activeScheduleKey
                val endMs = activeEndMs
                if (!scheduleKey.isNullOrEmpty() && endMs > 0L) {
                    prefs.edit()
                        .putString("bypass_schedule_key", scheduleKey)
                        .putLong("bypass_until_ms", endMs)
                        .apply()
                }
                stopSelf()
            } else {
                infoText.text = "Sai mã PIN!"
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            0,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START

        windowManager?.addView(overlayView, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (overlayView != null) {
            windowManager?.removeView(overlayView)
            overlayView = null
        }
        val prefs = getSharedPreferences("lock_state", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("overlay_active", false).apply()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}