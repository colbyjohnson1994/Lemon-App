package com.cjdesign.lemon.net

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles the "Cancel" action on the offline-download progress
 * notification: stops the manager's job (which disconnects the bundle
 * download mid-stream) so the server stops generating the zip.
 */
class DownloadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val vehicleId = intent.getLongExtra(EXTRA_VEHICLE_ID, -1L)
        if (vehicleId >= 0) OfflineDownloadManager.cancel(vehicleId)
    }

    companion object {
        const val EXTRA_VEHICLE_ID = "vehicle_id"
    }
}