package com.cjdesign.lemon.net

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.cjdesign.lemon.util.Notifications

/**
 * Foreground service (type dataSync) that keeps offline bundle downloads
 * alive while the app is minimized. The download itself runs in
 * [OfflineDownloadManager]'s app-scoped coroutine; this service only exists
 * to satisfy Android's background execution limits — a dataSync foreground
 * service keeps the process unfrozen and its network connection open, which
 * is what otherwise dies with "Software caused connection abort".
 *
 * The service's own notification is the same ongoing progress notification
 * (id 1001) the manager updates live, including its Cancel action.
 */
class DownloadService : android.app.Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val vehicleId = intent?.getLongExtra(DownloadCancelReceiver.EXTRA_VEHICLE_ID, 0L) ?: 0L
        val label = intent?.getStringExtra(EXTRA_LABEL).orEmpty()
        if (vehicleId == 0L && !OfflineDownloadManager.hasActiveDownloads()) {
            // Nothing to do (stale restart after process death) — stop quietly.
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            Notifications.ID_DOWNLOAD_PROGRESS,
            Notifications.buildProgressNotification(
                this, vehicleId, label.ifBlank { "manual" }, 0L,
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        Log.d("LemonUI", "DownloadService foreground id=$vehicleId label=$label")
        // NOT_STICKY: if the process is killed the download coroutine dies
        // with it, so an automatic restart would just strand a notification.
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_LABEL = "label"
    }
}