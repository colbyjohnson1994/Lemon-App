package com.cjdesign.lemon.net

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Tracks which garage vehicles have been downloaded for offline use.
 *
 * The marker lives inside the app's cache directory (same lifetime as
 * [PageCache]), so the "offline ready" status can never disagree with what
 * is actually on disk — clear the cache and the status clears with it.
 * The marker records every URL the crawler fetched, so removing an offline
 * copy deletes exactly those files and nothing else.
 */
object OfflineStore {

    data class Info(val pages: Int, val savedAt: Long, val urls: List<String>)

    private fun dir(context: Context): File = File(context.cacheDir, "offline").apply { mkdirs() }

    private fun markerFor(context: Context, manualPath: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
        val key = digest.digest(manualPath.lowercase().toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return File(dir(context), "$key.meta")
    }

    /** Offline status for a manual, or null when it has not been downloaded. */
    suspend fun status(context: Context, manualPath: String?): Info? {
        val path = manualPath ?: return null
        val file = markerFor(context, path)
        if (!file.exists()) return null
        return runCatching {
            val lines = file.readLines()
            val pages = lines.getOrNull(0)?.removePrefix("pages=")?.toIntOrNull() ?: 0
            val savedAt = lines.getOrNull(1)?.toLongOrNull() ?: 0L
            Info(pages, savedAt, lines.drop(2))
        }.getOrNull()
    }

    /** Records a completed crawl for [manualPath]. */
    suspend fun save(context: Context, manualPath: String, pages: Int, urls: List<String>) {
        val file = markerFor(context, manualPath)
        runCatching {
            val sb = StringBuilder()
            sb.append("pages=").append(pages).append('\n')
            sb.append(System.currentTimeMillis()).append('\n')
            urls.forEach { sb.append(it).append('\n') }
            file.writeText(sb.toString())
            android.util.Log.d("LemonUI", "OfflineStore: saved marker ${file.name} pages=$pages urls=${urls.size}")
        }.onFailure {
            android.util.Log.e("LemonUI", "OfflineStore: save failed", it)
        }
    }

    /**
     * Deletes every file a crawl recorded for [manualPath] plus the marker.
     * Returns how many cached files were removed.
     */
    suspend fun remove(context: Context, manualPath: String?, cache: PageCache): Int {
        val path = manualPath ?: return 0
        val info = status(context, path) ?: return 0
        var removed = 0
        for (url in info.urls) {
            if (cache.remove(url)) removed++
        }
        runCatching { markerFor(context, path).delete() }
        return removed
    }
}