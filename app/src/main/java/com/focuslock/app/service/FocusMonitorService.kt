package com.focuslock.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.focuslock.app.MainActivity
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs

class FocusMonitorService : Service() {

    private lateinit var prefs: FocusPrefs
    private lateinit var db: FocusDatabaseHelper
    private val handler = Handler(Looper.getMainLooper())
    private var loggedMinutes = false

    private val ticker = object : Runnable {
        override fun run() {
            if (prefs.isFocusSessionActive()) {
                updateNotification(prefs.remainingSeconds())
                handler.postDelayed(this, 1000L)
            } else {
                if (!loggedMinutes && prefs.focusDurationMinutes > 0) {
                    db.addFocusMinutes(prefs.focusDurationMinutes)
                    loggedMinutes = true
                }
                prefs.stopFocusSession()
                stopSelf()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = FocusPrefs(this)
        db = FocusDatabaseHelper(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        loggedMinutes = false
        val notification = buildNotification(prefs.remainingSeconds())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FocusLock Active Session",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps strict focus mode active in background"
        }
        nm.createNotificationChannel(channel)
    }

    private fun updateNotification(remainingSec: Long) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(remainingSec))
    }

    private fun buildNotification(remainingSec: Long): Notification {
        val h = remainingSec / 3600
        val m = (remainingSec % 3600) / 60
        val s = remainingSec % 60
        val timeText = if (h > 0) {
            String.format("%02d:%02d:%02d remaining", h, m, s)
        } else {
            String.format("%02d:%02d remaining", m, s)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val modeText = if (prefs.strictModeEnabled) "Strict Mode ON" else "Focus Mode ON"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("FocusLock • $modeText")
            .setContentText(timeText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "focuslock_channel"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, FocusMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FocusMonitorService::class.java))
        }
    }
}
