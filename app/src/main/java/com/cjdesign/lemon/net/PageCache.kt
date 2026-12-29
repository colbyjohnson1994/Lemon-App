package com.cjdesign.lemon.net

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Simple on-disk cache for fetched HTML pages and static resources
 * (stylesheets, icons). Keeps the app usable offline for anything the
 * user has already visited, and lets the WebView serve cached content
 * without hitting the network again.
 */
class PageCache(context: Context) {

    private val dir: File = File(context.cacheDir, "web").apply { mkdirs() }

    private fun keyFor(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun fileFor(url: String): File = File(dir, keyFor(url) + ".html")

    suspend fun putHtml(url: String, html: String) {
        runCatching { fileFor(url).writeText(html) }
    }

    suspend fun getHtml(url: String): String? =
        runCatching { if (fileFor(url).exists()) fileFor(url).readText() else null }.getOrNull()

    /** Synchronous variant for use inside WebViewClient callbacks (non-coroutine threads). */
    fun getHtmlSync(url: String): String? =
        runCatching { if (fileFor(url).exists()) fileFor(url).readText() else null }.getOrNull()

    suspend fun hasHtml(url: String): Boolean = fileFor(url).exists()

    suspend fun putResource(url: String, bytes: ByteArray) {
        runCatching { File(dir, keyFor(url) + ".bin").writeBytes(bytes) }
    }

    /** Synchronous variant for use inside WebViewClient callbacks (non-coroutine threads). */
    fun putResourceSync(url: String, bytes: ByteArray) {
        runCatching { File(dir, keyFor(url) + ".bin").writeBytes(bytes) }
    }

    suspend fun getResource(url: String): ByteArray? =
        runCatching {
            val f = File(dir, keyFor(url) + ".bin")
            if (f.exists()) f.readBytes() else null
        }.getOrNull()

    /** Synchronous variant for use inside WebViewClient callbacks (non-coroutine threads). */
    fun getResourceSync(url: String): ByteArray? =
        runCatching {
            val f = File(dir, keyFor(url) + ".bin")
            if (f.exists()) f.readBytes() else null
        }.getOrNull()

    /** Deletes the cached copies (HTML page and/or binary resource) of a URL.
     *  Returns true when anything was deleted. */
    fun remove(url: String): Boolean {
        val key = keyFor(url)
        var removed = false
        if (File(dir, key + ".html").delete()) removed = true
        if (File(dir, key + ".bin").delete()) removed = true
        return removed
    }

    /** Best-effort cleanup if the cache grows too large. */
    suspend fun trimIfLarge(maxBytes: Long = 64L * 1024 * 1024) {
        val files = dir.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        // Delete oldest first until under the limit.
        val ordered = files.sortedBy { it.lastModified() }
        var index = 0
        while (index < ordered.size && total > maxBytes) {
            val f = ordered[index]
            total -= f.length()
            f.delete()
            index++
        }
    }
}