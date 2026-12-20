package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.SegahPreferences
import com.example.data.model.AppNotification

object SegahNotificationHelper {
    const val CHANNEL_ID = "segah_alerts_high"
    private const val CHANNEL_NAME = "اعلان‌های سه‌گاه"
    private const val CHANNEL_DESC = "پیام‌های جدید، تلنگرها و شروع مطالعه اعضای گروه"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasSystemPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showSystemNotification(
        context: Context,
        notificationKey: String,
        title: String,
        body: String
    ): Boolean {
        ensureChannel(context)
        if (!hasSystemPermission(context)) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val requestCode = notificationKey.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return try {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Checks incoming unread notifications and posts Android system notifications
     * for any unseen items sent by other members.
     * Returns the latest notification summary string for an optional in-app snackbar.
     */
    fun dispatchNewNotifications(
        context: Context,
        preferences: SegahPreferences,
        notifications: List<AppNotification>,
        myMemberId: String,
        postSystemNotification: Boolean = true
    ): String? {
        val newestAny = notifications.maxByOrNull { it.createdAt }
        val prevAtMs = preferences.lastNotifiedAtMs
        val prevId = preferences.lastNotifiedId

        // First sync: initialize baseline without spamming historical notifications.
        if (prevAtMs == 0L && prevId.isEmpty()) {
            if (newestAny != null) {
                preferences.lastNotifiedAtMs = newestAny.createdAt
                preferences.lastNotifiedId = newestAny.id
            } else {
                preferences.lastNotifiedAtMs = System.currentTimeMillis()
            }
            return null
        }

        val unseen = notifications
            .filter { n ->
                !n.isRead &&
                    n.actorId != myMemberId &&
                    (n.createdAt > prevAtMs || (n.createdAt == prevAtMs && n.id != prevId))
            }
            .sortedBy { it.createdAt }

        if (newestAny != null && newestAny.createdAt >= prevAtMs) {
            preferences.lastNotifiedAtMs = newestAny.createdAt
            preferences.lastNotifiedId = newestAny.id
        }

        if (unseen.isEmpty() || !preferences.notificationsEnabled) return null

        if (postSystemNotification) {
            unseen.takeLast(5).forEach { n ->
                showSystemNotification(
                    context = context,
                    notificationKey = n.id,
                    title = n.title,
                    body = n.body
                )
            }
        }

        val latest = unseen.last()
        return "${latest.title}: ${latest.body}"
    }

    fun sendTestNotification(context: Context): Boolean {
        return showSystemNotification(
            context = context,
            notificationKey = "segah_test_${System.currentTimeMillis()}",
            title = "سه‌گاه",
            body = "اعلان‌های گوشی با موفقیت فعال هستند."
        )
    }
}
