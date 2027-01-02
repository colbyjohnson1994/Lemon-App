package com.cjdesign.lemon.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cjdesign.lemon.R
import com.cjdesign.lemon.net.DownloadCancelReceiver
import com.cjdesign.lemon.ui.MainActivity

/**
 * All app notifications in one place: channel creation, the Android 13+
 * permission check, and the download/update builders. Notification failures
 * (permission revoked, channel missing) are swallowed — notifications are a
 * convenience, never a requirement for the app to work.
 */
object Notifications {

    /** Live offline-download progress (low importance: no sound or heads-up). */
    const val CHANNEL_DOWNLOADS = "downloads"

    /** App-update availability. */
    const val CHANNEL_UPDATES = "updates"

    const val ID_DOWNLOAD_PROGRESS = 1001
    private const val ID_DOWNLOAD_RESULT = 1002
    private const val ID_UPDATE_AVAILABLE = 1003

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val downloads = NotificationChannel(
            CHANNEL_DOWNLOADS,
            "Offline downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "Progress for manuals saved for offline use" }
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            "App updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "New LEMON app releases" }
        manager.createNotificationChannel(downloads)
        manager.createNotificationChannel(updates)
    }

    /** False when the user denied notifications on Android 13+. */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        val granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
        return granted == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Ongoing "downloading" notification with a live byte counter and a
     * Cancel action wired to the download manager.
     */
    fun showDownloadProgress(context: Context, vehicleId: Long, label: String, bytesDone: Long) {
        post(context, ID_DOWNLOAD_PROGRESS, buildProgressNotification(context, vehicleId, label, bytesDone))
    }

    /**
     * Builds (without posting) the ongoing progress notification. Used both
     * for live updates and as the foreground-service notification so the two
     * never diverge.
     */
    fun buildProgressNotification(context: Context, vehicleId: Long, label: String, bytesDone: Long): Notification =
        NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Saving $label")
            .setContentText("${formatBytes(bytesDone)} saved…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(0, "Cancel", cancelIntent(context, vehicleId))
            .build()

    /** Final notification after a download succeeds; tapping opens the app. */
    fun showDownloadComplete(context: Context, label: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$label saved offline")
            .setContentText("Open it from your Garage any time.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        post(context, ID_DOWNLOAD_RESULT, notification)
    }

    /** Final notification after a download fails, with the error text. */
    fun showDownloadFailed(context: Context, label: String, error: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Couldn't save $label")
            .setContentText(error)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        post(context, ID_DOWNLOAD_RESULT, notification)
    }

    /** Posts the "update available" notification; tapping opens the release page. */
    fun showUpdateAvailable(context: Context, version: String, htmlUrl: String) {
        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("LEMON update available")
            .setContentText("Version $version is ready to install.")
            .setAutoCancel(true)
        if (htmlUrl.isNotBlank()) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    context, 1,
                    Intent(Intent.ACTION_VIEW, Uri.parse(htmlUrl)),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
        } else {
            builder.setContentIntent(openAppIntent(context))
        }
        post(context, ID_UPDATE_AVAILABLE, builder.build())
    }

    /** Removes the ongoing progress notification (e.g. after cancel/finish). */
    fun cancelDownloadNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_DOWNLOAD_PROGRESS)
    }

    private fun cancelIntent(context: Context, vehicleId: Long): PendingIntent {
        val intent = Intent(context, DownloadCancelReceiver::class.java)
            .putExtra(DownloadCancelReceiver.EXTRA_VEHICLE_ID, vehicleId)
        return PendingIntent.getBroadcast(
            context, vehicleId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun post(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight — nothing we can do.
        }
    }
}