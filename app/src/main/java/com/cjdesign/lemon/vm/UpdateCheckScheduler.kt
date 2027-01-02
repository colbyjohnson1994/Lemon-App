package com.cjdesign.lemon.vm

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules (or cancels) the daily background update check. Called from app
 * start and whenever the user flips the "check for updates automatically"
 * toggle in Settings.
 */
object UpdateCheckScheduler {

    private const val WORK_NAME = "lemon-update-check"

    fun sync(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            // UPDATE replaces a pending request with a new period but keeps
            // the last run time, so repeated syncs don't reset the schedule.
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}