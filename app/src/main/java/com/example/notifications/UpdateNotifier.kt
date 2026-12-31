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

object UpdateNotifier {
    const val CHANNEL_UPDATES = "goat_updates"
    const val CHANNEL_INSTALLS = "goat_installs"
    const val CHANNEL_CRASHES = "goat_crashes"
    const val CHANNEL_INSTALL_ACTION = "goat_install_action"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val EXTRA_APP_ID = "extra_app_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            context.getString(R.string.notif_channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_updates_desc)
        }

        val installs = NotificationChannel(
            CHANNEL_INSTALLS,
            context.getString(R.string.notif_channel_installs_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_installs_desc)
        }

        val crashes = NotificationChannel(
            CHANNEL_CRASHES,
            context.getString(R.string.notif_channel_crashes_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_crashes_desc)
        }

        // High importance (unlike the quiet CHANNEL_INSTALLS) because this is the
        // user's only reliable way to finish an install the system silently
        // couldn't confirm in the background — it needs to be seen, not buried.
        val installAction = NotificationChannel(
            CHANNEL_INSTALL_ACTION,
            context.getString(R.string.notif_channel_install_action_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_install_action_desc)
        }

        manager.createNotificationChannels(listOf(updates, installs, crashes, installAction))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notifyNewUpdate(
        context: Context,
        appId: String,
        appName: String,
        versionName: String,
        releaseNotes: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, "store")
            putExtra(EXTRA_APP_ID, appId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            appId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$appName v$versionName available")
            .setContentText(releaseNotes.ifBlank { "Tap to inspect release notes and update." })
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(releaseNotes.ifBlank { "A new version of $appName is ready to install via Goat Store." })
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(appId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    /**
     * Android can silently drop a background app's `startActivity` call for the
     * system install-confirmation dialog (background-activity-launch restrictions,
     * stricter still on MIUI and similar OEM skins) — with no exception thrown, so
     * the app has no way to detect the drop. The confirmation session then just
     * sits there until it times out, and the user is left watching "Installing…"
     * with nothing happening. A notification tap is always allowed to start an
     * activity, so this is posted as a reliable fallback path every time the
     * system asks for confirmation — not only when the direct launch throws.
     */
    fun notifyInstallAction(
        context: Context,
        confirmIntent: Intent,
        appLabel: String,
        notifId: Int
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_INSTALL_ACTION)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tap to finish installing $appLabel")
            .setContentText("Goat Store needs your confirmation to install this update.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOngoing(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    fun clearInstallAction(context: Context, notifId: Int) {
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    fun notifyInstallResult(
        context: Context,
        title: String,
        message: String,
        notifId: Int = 9100
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, "dashboard")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_INSTALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Ignored
        }
    }

    /** The ongoing notification with a progress bar. A negative percent means "still working". */
    fun showProgress(context: Context, key: String, title: String, step: String, percent: Int, upload: Boolean) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val open = PendingIntent.getActivity(
            context,
            key.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_INSTALLS)
            .setSmallIcon(if (upload) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (percent >= 0) "$step $percent%" else step)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(progressId(key), notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    fun clearProgress(context: Context, key: String) {
        NotificationManagerCompat.from(context).cancel(progressId(key))
    }

    private fun progressId(key: String) = "progress:$key".hashCode()

    fun notifyCrashAlert(
        context: Context,
        title: String,
        detail: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, "analytics")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_CRASHES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(9200, notification)
        } catch (_: SecurityException) {
            // Ignored
        }
    }
}
