package com.fb.adfree.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.fb.adfree.MainActivity
import com.fb.adfree.R

/**
 * Lightweight mediaPlayback Foreground Service that holds a PARTIAL_WAKE_LOCK and WifiLock
 * ONLY while the user explicitly enables "Tắt màn hình (nghe tiếng)" so Android 11-15
 * (HyperOS/OneUI/ColorOS) never freezes the WebView network sockets or cuts video streaming.
 * Stops immediately when the screen is unlocked or the app returns to foreground.
 */
class ScreenOffMediaService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensurePlaybackChannel()
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_PLAYBACK)
            .setSmallIcon(R.drawable.ic_stat_fb_adfree)
            .setColor(0xFF1877F2.toInt())
            .setContentTitle("Đang phát Reels/Video khi tắt màn hình")
            .setContentText("Giữ kết nối mạng ổn định · Chạm để quay lại FB AdFree")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }

        acquireLocks()
        return START_NOT_STICKY
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "FbAdFree:ScreenOffMediaWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                // Max 3 hours safety timeout so battery can never drain indefinitely
                wakeLock?.acquire(3L * 60L * 60L * 1000L)
            }
        }

        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "FbAdFree:ScreenOffMediaWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun ensurePlaybackChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_PLAYBACK,
            "Phát âm thanh khi tắt màn hình",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Giữ kết nối mạng ổn định cho Reels/Video khi bạn bấm nút Tắt màn hình"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_PLAYBACK = "fb_adfree_screen_off_playback"
        private const val NOTIFICATION_ID = 3810
        private const val ACTION_START = "com.fb.adfree.action.START_SCREEN_OFF_MEDIA"
        private const val ACTION_STOP = "com.fb.adfree.action.STOP_SCREEN_OFF_MEDIA"

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, ScreenOffMediaService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, ScreenOffMediaService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.applicationContext.stopService(intent)
            }
        }
    }
}
