package com.cjdesign.lemon.vm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cjdesign.lemon.App

/**
 * Periodic background check of GitHub Releases (see [UpdateCheckScheduler]).
 * Delegates to [UpdateManager.checkSilently]: posts the "update available"
 * notification when a newer release exists, otherwise finishes quietly.
 */
class UpdateCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return runCatching { App.updateManager.checkSilently() }
            .fold(
                onSuccess = { Result.success() },
                onFailure = {
                    // Transient network errors are fine — try again next period.
                    android.util.Log.w("LemonUI", "Background update check failed", it)
                    Result.retry()
                },
            )
    }
}