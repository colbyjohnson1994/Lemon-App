package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import com.cjdesign.lemon.net.BundleDownloader
import com.cjdesign.lemon.net.OfflineStore
import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.cjdesign.lemon.net.DirectoryItem

class GarageViewModel : ViewModel() {

    /** Progress of an in-progress offline bundle download for one vehicle.
     *  [error] is non-null when the last attempt failed (the entry stays so
     *  the card can offer a retry). */
    data class OfflineDownload(val bytesDone: Long, val error: String? = null)

    private val _downloads = MutableStateFlow<Map<Long, OfflineDownload>>(emptyMap())
    val downloads: StateFlow<Map<Long, OfflineDownload>> = _downloads.asStateFlow()

    private val downloadJobs = mutableMapOf<Long, Job>()

    /**
     * Bumped whenever offline-cache state changes outside of an active
     * download (e.g. removing a copy), so the Garage screen re-checks
     * statuses. Without this the card would keep showing stale info.
     */
    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    /** One selectable option from the site (label shown to the user + site path). */
    data class SiteOption(val label: String, val sitePath: String)

    /**
     * A model on a year page. Models that have engine variants (the site's
     * `li-folder` items like "Canyon 2WD") carry their engines as children;
     * single-page models (e.g. "Jimmy (CANADA) V6-4.3L VIN X") have none and
     * are their own manual root.
     */
    data class EngineChoice(val label: String, val sitePath: String)
    data class ModelChoice(
        val label: String,
        /** Site path of the model's own page; null when engines must be picked. */
        val sitePath: String?,
        val engines: List<EngineChoice>,
        /** Source database section on the year page: "CHARM" or "LEMON" (null when unknown). */
        val database: String? = null,
    )

    val vehicles: StateFlow<List<Vehicle>> =
        App.database.vehicleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Live list of makes from the site root (drives the Make dropdown). */
    suspend fun fetchMakes(): List<SiteOption> {
        val parsed = App.client.fetchDirectory("", App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { SiteOption(it.title, it.sitePath) }
    }

    /** Live list of years for a make (drives the Year dropdown), newest first. */
    suspend fun fetchYears(make: String): List<SiteOption> {
        val parsed = App.client.fetchDirectory(make, App.siteParser)
        val options = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { SiteOption(it.title, it.sitePath) }
        return SiteOptions.sortedYearsNewestFirst(options)
    }

    /**
     * Live model list for a make+year (drives the Model dropdown), preserving
     * the page's model grouping: engine variants of one model become children
     * of a single model entry instead of a flat, ambiguous engine pile.
     */
    suspend fun fetchModels(make: String, year: String): List<ModelChoice> {
        val parsed = App.client.fetchDirectory("$make/$year", App.siteParser)
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        return buildModelChoices(items)
    }

    fun add(vehicle: Vehicle) {
        viewModelScope.launch {
            val id = App.database.vehicleDao().insert(vehicle)
            if (vehicle.isPrimary) {
                App.database.vehicleDao().clearPrimary()
                App.database.vehicleDao().setPrimary(id, true)
            }
        }
    }

    fun update(vehicle: Vehicle) {
        viewModelScope.launch {
            App.database.vehicleDao().update(vehicle)
            if (vehicle.isPrimary) {
                App.database.vehicleDao().clearPrimary()
                App.database.vehicleDao().setPrimary(vehicle.id, true)
            }
        }
    }

    fun delete(vehicle: Vehicle) {
        viewModelScope.launch {
            // Orphan bookmarks keep working (vehicleId becomes stale but is filtered out).
            App.database.vehicleDao().delete(vehicle)
        }
    }

    fun setPrimary(vehicle: Vehicle) {
        viewModelScope.launch {
            App.database.vehicleDao().clearPrimary()
            App.database.vehicleDao().setPrimary(vehicle.id, true)
        }
    }

    // --- Offline caching ("save for offline use") ---

    /**
     * Downloads the vehicle's whole manual as the site's self-contained
     * .zip bundle — the same file the website's "Download .zip for offline
     * use" button serves — with byte-level progress. One request instead of
     * thousands of page fetches, so the server barely notices; canceling
     * closes the connection and the server stops generating immediately.
     */
    fun cacheOffline(vehicle: Vehicle) {
        val path = vehicle.manualPath ?: return
        if (downloadJobs.containsKey(vehicle.id)) return
        android.util.Log.d("LemonUI", "Garage: offline download start id=${vehicle.id} path=$path")
        val job = viewModelScope.launch {
            _downloads.value = _downloads.value + (vehicle.id to OfflineDownload(0))
            var keepErrorEntry = false
            try {
                OfflineStore.clearPartial(App.instance, path)
                val bytes = downloadBundleZip(vehicle.id, path)
                OfflineStore.save(App.instance, path, bytes)
                _refreshTick.value += 1
                android.util.Log.d("LemonUI", "Garage: offline download done bytes=$bytes")
            } catch (e: CancellationException) {
                // User pressed Cancel: the downloader already cleaned up the
                // partial file; cancelOffline() removes the progress entry.
                throw e
            } catch (e: Exception) {
                android.util.Log.e("LemonUI", "Garage: offline download failed", e)
                _downloads.value = _downloads.value +
                    (vehicle.id to OfflineDownload(0, e.message ?: "Download failed"))
                keepErrorEntry = true
            } finally {
                downloadJobs.remove(vehicle.id)
            }
            if (!keepErrorEntry) _downloads.value = _downloads.value - vehicle.id
        }
        downloadJobs[vehicle.id] = job
    }

    /**
     * Fetches the bundle zip. The site's bundle endpoint only accepts
     * 3-segment vehicle paths (make/year/model); deeper manual paths (an
     * engine subfolder) fall back to the parent model folder, whose bundle
     * is a superset of the engine's pages.
     */
    private suspend fun downloadBundleZip(vehicleId: Long, manualPath: String): Long {
        val base = App.settings.baseUrl.value
        val target = OfflineStore.zipFile(App.instance, manualPath)
        val attempts = mutableListOf("bundle/" + manualPath.trim('/'))
        val segments = manualPath.split('/').filter { it.isNotEmpty() }
        if (segments.size > 3) attempts.add("bundle/" + segments.take(3).joinToString("/"))

        var lastError: Exception? = null
        for (attempt in attempts) {
            try {
                return BundleDownloader.download(PathUtils.toUrl(base, attempt), target) { done ->
                    _downloads.value = _downloads.value + (vehicleId to OfflineDownload(done))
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

    /**
     * Stops an in-progress download for real: the job cancellation makes the
     * downloader disconnect mid-stream, so the server stops generating the
     * zip right away instead of grinding on after "Cancel".
     */
    fun cancelOffline(vehicleId: Long) {
        downloadJobs.remove(vehicleId)?.cancel()
        _downloads.value = _downloads.value - vehicleId
    }

    /** Drops a failed-download entry so the card returns to "Save offline". */
    fun dismissDownloadError(vehicleId: Long) {
        _downloads.value = _downloads.value - vehicleId
    }

    /** Which vehicles already have an offline bundle, with sizes. */
    suspend fun offlineStatuses(vehicles: List<Vehicle>): Map<Long, OfflineStore.Info> =
        withContext(Dispatchers.IO) {
            vehicles.mapNotNull { v ->
                OfflineStore.status(App.instance, v.manualPath)?.let { v.id to it }
            }.toMap()
        }

    /** Deletes the offline bundle of a vehicle's manual (the vehicle stays). */
    fun removeOffline(vehicle: Vehicle) {
        viewModelScope.launch {
            OfflineStore.remove(App.instance, vehicle.manualPath)
            _refreshTick.value += 1
        }
    }

    companion object {
        /**
         * Groups parsed year-page items into models. Items carrying a model
         * folder label (`group`) become engine children of that model;
         * standalone pages are models in their own right. Pure function so it
         * can be unit-tested without the network.
         */
        fun buildModelChoices(items: List<DirectoryItem>): List<ModelChoice> {
            // LinkedHashMap keeps first-appearance (page) order.
            val byLabel = LinkedHashMap<String, ModelChoice>()
            for (item in items) {
                val database = item.databaseName()
                val group = item.group
                if (group != null) {
                    val choice = byLabel.getOrPut(group) { ModelChoice(group, null, emptyList(), database) }
                    val engineLabel = item.title.removePrefix("$group ")
                    byLabel[group] = choice.copy(engines = choice.engines + EngineChoice(engineLabel, item.sitePath))
                } else {
                    // Standalone page: model and engine are one (its title is the full name).
                    byLabel.getOrPut(item.title) { ModelChoice(item.title, item.sitePath, emptyList(), database) }
                }
            }
            // Group by database (CHARM before LEMON), alphabetical within each.
            return byLabel.values.sortedWith(compareBy({ databaseRank(it.database) }, { it.label }))
        }

        /** "Database: CHARM" section headings become "CHARM"; anything else passes through. */
        fun DirectoryItem.databaseName(): String? =
            section?.removePrefix("Database:")?.trim()?.ifEmpty { null }

        /** CHARM first, then LEMON, then unknown/none — stable grouping for dropdowns. */
        fun databaseRank(database: String?): Int = when (database?.uppercase()) {
            "CHARM" -> 0
            "LEMON" -> 1
            else -> 2
        }
    }
}