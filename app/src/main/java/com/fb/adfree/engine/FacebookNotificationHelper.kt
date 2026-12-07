package com.fb.adfree.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fb.adfree.MainActivity
import com.fb.adfree.R

/**
 * Manages native Android system notifications for Facebook alerts, Messenger badges,
 * and media downloads. Runs 100% locally with zero third-party push servers.
 */
object FacebookNotificationHelper {

    const val CHANNEL_ALERTS = "fb_adfree_alerts_v2"
    const val EXTRA_OPEN_URL = "com.fb.adfree.EXTRA_OPEN_URL"

    private const val NOTIFICATION_ID_TEST = 3709
    private const val BRAND_ACCENT_BLUE = 0xFF1877F2.toInt()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Thông báo Facebook & Tin nhắn",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Hiển thị thông báo nổi trên điện thoại khi có thông báo Facebook hoặc tin nhắn mới"
            enableVibration(true)
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(alertsChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val ch = manager?.getNotificationChannel(CHANNEL_ALERTS)
            if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun showRealNotification(
        context: Context,
        item: RealFacebookNotification
    ): Boolean {
        if (item.body.isBlank()) return false
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val notificationId = 3800 + (kotlin.math.abs(item.id.hashCode()) % 900)
        val pendingIntent = buildOpenUrlPendingIntent(
            context = context,
            requestCode = notificationId,
            url = item.targetUrl
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_fb_adfree)
            .setColor(BRAND_ACCENT_BLUE)
            .setContentTitle(item.title.ifBlank { "Thông báo Facebook" })
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun showTestNotification(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val pendingIntent = buildOpenUrlPendingIntent(
            context = context,
            requestCode = NOTIFICATION_ID_TEST,
            url = "https://m.facebook.com/notifications.php"
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_fb_adfree)
            .setColor(BRAND_ACCENT_BLUE)
            .setContentTitle("FB AdFree v4.2.1 đã bật thông báo")
            .setContentText("Bạn sẽ nhận được thông báo điện thoại ngay khi có thông báo hoặc tin nhắn Facebook mới.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Bạn sẽ nhận được thông báo điện thoại ngay khi có thông báo hoặc tin nhắn Facebook mới.")
            )
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TEST, notification)
            true
        }.getOrDefault(false)
    }

    private fun buildOpenUrlPendingIntent(
        context: Context,
        requestCode: Int,
        url: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_URL, url)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }
}
