package com.cjdesign.lemon.net

import android.content.Intent
import androidx.core.content.ContextCompat
import com.cjdesign.lemon.App
import com.cjdesign.lemon.util.Notifications
import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owner of offline bundle downloads, so they keep running when the user
 * leaves the Garage screen or backgrounds the app: while any download is
 * active, [DownloadService] runs as a dataSync foreground service (which is
 * what keeps the process and its network connection alive in the
 * background). Each active download drives a live progress notification;
 * completion and failure get their own one-shot notifications.
 *
 * The Garage screen observes [states] and renders the same info inline.
 */
object OfflineDownloadManager {

    /** Per-vehicle download state. [error] non-null means the last attempt failed. */
    data class DownloadState(
        val label: String,
        val bytesDone: Long,
        val error: String? = null,
    )

    private val _states = MutableStateFlow<Map<Long, DownloadState>>(emptyMap())
    val states: StateFlow<Map<Long, DownloadState>> = _states.asStateFlow()

    /** Bumped whenever a download finishes or is removed, so screens can re-check statuses. */
    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = mutableMapOf<Long, Job>()

    /** True while a download for this vehicle is actually running. */
    fun isActive(vehicleId: Long): Boolean = jobs.containsKey(vehicleId)

    /** True while any download is running (gates the foreground service). */
    fun hasActiveDownloads(): Boolean = jobs.isNotEmpty()

    /** Starts (or ignores a duplicate of) the bundle download for one vehicle. */
    fun start(vehicleId: Long, manualPath: String, label: String) {
        if (manualPath.isEmpty() || jobs.containsKey(vehicleId)) return
        val context = App.instance
        Notifications.ensureChannels(context)
        android.util.Log.d("LemonUI", "Offline download start id=$vehicleId path=$manualPath")
        _states.value = _states.value + (vehicleId to DownloadState(label, 0))
        Notifications.showDownloadProgress(context, vehicleId, label, 0)
        // Promote the process to a dataSync foreground service so the
        // download survives the app being minimized.
        ContextCompat.startForegroundService(
            context,
            Intent(context, DownloadService::class.java)
                .putExtra(DownloadCancelReceiver.EXTRA_VEHICLE_ID, vehicleId)
                .putExtra(DownloadService.EXTRA_LABEL, label),
        )

        val job = scope.launch {
            var keepErrorEntry = false
            try {
                OfflineStore.clearPartial(context, manualPath)
                val bytes = downloadBundleZip(vehicleId, manualPath)
                OfflineStore.save(context, manualPath, bytes)
                _refreshTick.value += 1
                android.util.Log.d("LemonUI", "Offline download done id=$vehicleId bytes=$bytes")
                Notifications.cancelDownloadNotification(context)
                Notifications.showDownloadComplete(context, label)
            } catch (e: CancellationException) {
                // User pressed Cancel (in-app or from the notification): the
                // downloader already deleted the partial file and disconnected.
                Notifications.cancelDownloadNotification(context)
                throw e
            } catch (e: Exception) {
                android.util.Log.e("LemonUI", "Offline download failed id=$vehicleId", e)
                val message = e.message ?: "Download failed"
                _states.value = _states.value +
                    (vehicleId to DownloadState(label, 0, error = message))
                Notifications.cancelDownloadNotification(context)
                Notifications.showDownloadFailed(context, label, message)
                keepErrorEntry = true
            } finally {
                jobs.remove(vehicleId)
                stopServiceIfIdle()
            }
            if (!keepErrorEntry) _states.value = _states.value - vehicleId
        }
        jobs[vehicleId] = job
    }

    /**
     * Stops an in-progress download for real: cancelling the job makes the
     * downloader disconnect mid-stream, so the server stops generating the
     * zip right away instead of grinding on after "Cancel".
     */
    fun cancel(vehicleId: Long) {
        jobs.remove(vehicleId)?.cancel()
        _states.value = _states.value - vehicleId
        Notifications.cancelDownloadNotification(App.instance)
        stopServiceIfIdle()
    }

    /** Drops a failed-download entry so the card returns to "Save offline". */
    fun dismissError(vehicleId: Long) {
        _states.value = _states.value - vehicleId
    }

    /** Deletes a vehicle's stored bundle (the vehicle itself stays). */
    fun removeOffline(manualPath: String?) {
        if (manualPath.isNullOrEmpty()) return
        scope.launch {
            OfflineStore.remove(App.instance, manualPath)
            _refreshTick.value += 1
        }
    }

    /** Stops the foreground service once no downloads are in flight. */
    private fun stopServiceIfIdle() {
        if (jobs.isEmpty()) {
            runCatching {
                App.instance.stopService(Intent(App.instance, DownloadService::class.java))
            }
        }
    }

    /**
     * Fetches the bundle zip. The site's bundle endpoint only accepts
     * 3-segment vehicle paths (make/year/model); deeper manual paths (an
     * engine subfolder) fall back to the parent model folder, whose bundle
     * is a superset of the engine's pages.
     */
    private suspend fun downloadBundleZip(vehicleId: Long, manualPath: String): Long {
        val base = App.settings.baseUrl.value
        val context = App.instance
        val target = OfflineStore.zipFile(context, manualPath)
        val attempts = mutableListOf("bundle/" + manualPath.trim('/'))
        val segments = manualPath.split('/').filter { it.isNotEmpty() }
        if (segments.size > 3) attempts.add("bundle/" + segments.take(3).joinToString("/"))

        val label = _states.value[vehicleId]?.label ?: "manual"
        var lastError: Exception? = null
        for (attempt in attempts) {
            try {
                return BundleDownloader.download(PathUtils.toUrl(base, attempt), target) { done ->
                    _states.value = _states.value +
                        (vehicleId to DownloadState(label, done))
                    Notifications.showDownloadProgress(context, vehicleId, label, done)
                }.sizeBytes
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                // Only retry with the parent folder when this path itself
                // wasn't found as a bundle; rate-limit/server-busy errors
                // would just fail again (bigger bundle, same limit).
                val notABundleHere = e is BundleDownloader.BundleException &&
                    (e.httpCode == 404 || e.httpCode in 200..399)
                if (!notABundleHere || attempts.size == 1) throw e
            }
        }
        throw lastError ?: error("Bundle download failed")
    }
}