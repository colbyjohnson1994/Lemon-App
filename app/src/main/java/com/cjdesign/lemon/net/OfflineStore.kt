package com.cjdesign.lemon.net

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Tracks which garage vehicles have an offline .zip bundle on disk.
 *
 * The bundle is the site's own "Download .zip for offline use" file —
 * one request, self-contained (rewritten links, images, styles). It lives
 * in the app's cache directory (same lifetime as [PageCache]), so the
 * "offline ready" status can never disagree with what is actually on disk:
 * clear the cache and the status clears with it.
 */
object OfflineStore {

    data class Info(val sizeBytes: Long, val savedAt: Long)

    /** Stable per-manual key; also used by the offline WebView route. */
    fun keyFor(manualPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(manualPath.lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun dir(context: Context): File = File(context.cacheDir, "offline").apply { mkdirs() }

    /** The saved bundle zip, or where it will be saved. */
    fun zipFile(context: Context, manualPath: String): File =
        File(dir(context), "${keyFor(manualPath)}.zip")

    /** In-progress download target (renamed to [zipFile] on success). */
    fun partialFile(context: Context, manualPath: String): File =
        File(dir(context), "${keyFor(manualPath)}.zip.part")

    private fun markerFor(context: Context, manualPath: String): File =
        File(dir(context), "${keyFor(manualPath)}.bundle")

    /** Offline status for a manual, or null when it has no bundle on disk. */
    suspend fun status(context: Context, manualPath: String?): Info? {
        val path = manualPath ?: return null
        val zip = zipFile(context, path)
        if (!zip.exists()) return null
        return runCatching {
            val lines = markerFor(context, path).readLines()
            val size = lines.getOrNull(0)?.removePrefix("size=")?.toLongOrNull() ?: zip.length()
            val savedAt = lines.getOrNull(1)?.toLongOrNull() ?: 0L
            Info(size, savedAt)
        }.getOrNull() ?: Info(zip.length(), 0L)
    }

    /** Records a completed bundle download for [manualPath]. */
    suspend fun save(context: Context, manualPath: String, sizeBytes: Long) {
        val file = markerFor(context, manualPath)
        runCatching {
            val sb = StringBuilder()
            sb.append("size=").append(sizeBytes).append('\n')
            sb.append(System.currentTimeMillis()).append('\n')
            file.writeText(sb.toString())
            android.util.Log.d("LemonUI", "OfflineStore: saved marker ${file.name} size=$sizeBytes")
        }.onFailure {
            android.util.Log.e("LemonUI", "OfflineStore: save failed", it)
        }
    }

    /** Deletes any leftover partial download for [manualPath]. */
    suspend fun clearPartial(context: Context, manualPath: String) {
        runCatching { partialFile(context, manualPath).delete() }
    }

    /** Deletes the offline bundle for [manualPath]. True when something was removed. */
    suspend fun remove(context: Context, manualPath: String?): Boolean {
        val path = manualPath ?: return false
        var removed = false
        runCatching {
            if (zipFile(context, path).delete()) removed = true
            if (markerFor(context, path).delete()) removed = true
            if (partialFile(context, path).delete()) removed = true
        }
        return removed
    }
}