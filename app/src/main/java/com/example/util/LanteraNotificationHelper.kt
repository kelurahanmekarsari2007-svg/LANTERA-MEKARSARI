package com.example.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicInteger

enum class ActivityCategory(val label: String) {
    SURAT("Layanan Surat"),
    PENGADUAN("Pengaduan Warga"),
    PETUGAS("Loket Petugas"),
    PROFIL("Biodata & Profil"),
    UMUM("Aktivitas LANTERA")
}

data class ActivityNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val category: ActivityCategory,
    val targetTabName: String? = null,
    val openStaffDesk: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val isError: Boolean = false
)

data class NotificationNavigationTarget(
    val targetTabName: String? = null,
    val openStaffDesk: Boolean = false,
    val eventKey: Long = System.nanoTime()
)

object LanteraNotificationHelper {

    const val CHANNEL_ID = "lantera_activity_popup_channel"
    const val EXTRA_TARGET_TAB = "extra_lantera_target_tab"
    const val EXTRA_OPEN_STAFF_DESK = "extra_lantera_open_staff_desk"

    private const val PREFS_NAME = "lantera_notification_prefs"
    private const val KEY_POPUP_ENABLED = "popup_notifications_enabled"
    private const val BRAND_EMERALD_COLOR = 0xFF0D5C43.toInt()
    private val notificationIdCounter = AtomicInteger(1000)

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null && existing.importance >= NotificationManager.IMPORTANCE_HIGH) {
            return
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableLights(true)
            lightColor = BRAND_EMERALD_COLOR
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
            setSound(soundUri, audioAttrs)
        }
        manager.createNotificationChannel(channel)
    }

    fun isFloatingNotificationsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_POPUP_ENABLED, true)
    }

    fun setFloatingNotificationsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_POPUP_ENABLED, enabled)
            .apply()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun showHeadsUpNotification(
        context: Context,
        item: ActivityNotificationItem
    ) {
        if (!isFloatingNotificationsEnabled(context)) return
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val notificationId = notificationIdCounter.incrementAndGet()
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            item.targetTabName?.let { putExtra(EXTRA_TARGET_TAB, it) }
            putExtra(EXTRA_OPEN_STAFF_DESK, item.openStaffDesk)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lantera_notification)
            .setColor(BRAND_EMERALD_COLOR)
            .setContentTitle(item.title)
            .setContentText(item.message)
            .setSubText(item.category.label)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (item.isError) NotificationCompat.CATEGORY_ERROR
                else NotificationCompat.CATEGORY_STATUS
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0L, 180L, 90L, 180L))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun parseNavigationTarget(intent: Intent?): NotificationNavigationTarget? {
        if (intent == null) return null
        val tabName = intent.getStringExtra(EXTRA_TARGET_TAB)
        val openStaff = intent.getBooleanExtra(EXTRA_OPEN_STAFF_DESK, false)
        if (tabName == null && !openStaff) return null
        return NotificationNavigationTarget(
            targetTabName = tabName,
            openStaffDesk = openStaff
        )
    }
}
