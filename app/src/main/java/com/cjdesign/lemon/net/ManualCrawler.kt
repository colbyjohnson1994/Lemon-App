package com.cjdesign.lemon.net

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.URI
import java.util.Collections

/**
 * Downloads a whole vehicle manual for offline use.
 *
 * Walks the manual's directory tree breadth-first (a few pages at a time,
 * politely), fetching every page — directory listings and content pages —
 * through [LemonClient] so everything lands in the shared [PageCache]. The
 * Browse and WebView viewers already fall back to that cache when the
 * network is gone, so a crawled manual simply keeps working offline with no
 * extra machinery.
 *
 * Cross-reference aliases ("hyperlink/..." paths) and anything outside the
 * manual's own subtree are skipped; a visited set keeps the crawl finite
 * even though directory pages inline their whole subtree.
 */
class ManualCrawler(
    private val client: LemonClient,
    private val parser: SiteParser,
) {

    data class Progress(val pagesDone: Int, val currentPage: String)

    data class Result(
        /** Number of pages (plus assets) fetched during this crawl. */
        val pagesCached: Int,
        /** Every URL recorded in the cache by this crawl, for removal later. */
        val urls: List<String>,
        /** True when the crawl hit [maxPages] and stopped early. */
        val stoppedEarly: Boolean,
    )

    private suspend fun crawlInner(
        manualPath: String,
        maxPages: Int,
        onProgress: (Progress) -> Unit,
    ): Result = coroutineScope {
        val visited = Collections.synchronizedSet(mutableSetOf<String>())
        val fetchedUrls = Collections.synchronizedList(mutableListOf<String>())
        val assetUrls = Collections.synchronizedSet(mutableSetOf<String>())
        val semaphore = Semaphore(CONCURRENCY)

        if (!visited.add(manualPath.lowercase())) {
            return@coroutineScope Result(0, emptyList(), false)
        }

        var currentLevel = listOf(manualPath)
        var done = 0
        var stoppedEarly = false

        while (currentLevel.isNotEmpty() && !stoppedEarly) {
            // Process in small batches so a huge inlined directory page
            // (the site's "full tree" pages can list thousands of entries)
            // does not spawn thousands of coroutines at once.
            val nextChildren = mutableListOf<String>()
            var index = 0
            while (index < currentLevel.size && !stoppedEarly) {
                val batch = currentLevel.subList(index, minOf(index + BATCH, currentLevel.size))
                index += BATCH
                val results = batch.map { path ->
                    async {
                        semaphore.withPermit {
                            runCatching { processPage(path, manualPath, fetchedUrls, assetUrls) }.getOrNull()
                        }
                    }
                }.awaitAll()
                done += results.count { it != null }
                onProgress(Progress(done, batch.last()))
                nextChildren.addAll(results.filterNotNull().flatten())
                if (done >= maxPages) stoppedEarly = true
            }
            currentLevel = nextChildren.filter { visited.add(it.lowercase()) }
        }

        Result(done, fetchedUrls.toList(), stoppedEarly)
    }

    /**
     * Fetches one page into the cache and returns the site paths of its
     * children (empty for content pages). Throws on fetch failure; the
     * caller swallows per-page errors so one bad page cannot stop the crawl.
     */
    private suspend fun processPage(
        sitePath: String,
        manualPath: String,
        fetchedUrls: MutableList<String>,
        assetUrls: MutableSet<String>,
    ): List<String> {
        val url = client.urlFor(sitePath)
        val (html, served) = client.fetchCachedPair(url)
        val base = served ?: url
        fetchedUrls.add(url)

        // Pre-cache assets the page references (diagram images, stylesheets)
        // so the WebView renders fully offline too.
        cacheAssets(html, base, fetchedUrls, assetUrls)

        val parsed = parser.parseDirectory(html, base)
        if (!parsed.isDirectory) return emptyList()

        return parsed.items
            .filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { it.sitePath }
            .filter { isWithinManual(it, manualPath) }
            .filter { !it.contains("hyperlink/", ignoreCase = true) }
    }

    /** True when [childPath] stays inside the vehicle's own manual subtree. */
    private fun isWithinManual(childPath: String, manualPath: String): Boolean {
        val root = manualPath.trimEnd('/')
        val child = childPath.trimEnd('/')
        return child.equals(root, ignoreCase = true) ||
            child.startsWith("$root/", ignoreCase = true)
    }

    /**
     * Extracts image/stylesheet URLs referenced by a content page and fetches
     * each one (cache-first). Handles the site's single- and double-quoted
     * markup and its extension-less image URLs.
     */
    private suspend fun cacheAssets(
        html: String,
        baseUrl: String,
        fetchedUrls: MutableList<String>,
        assetUrls: MutableSet<String>,
    ) {
        val candidates = mutableListOf<String>()
        Regex("<img[^>]*\\bsrc=['\"]?([^'\"\\s>]+)").findAll(html).forEach { candidates.add(it.groupValues[1]) }
        Regex("<link[^>]*\\bhref=['\"]?([^'\"\\s>]+)").findAll(html).forEach { candidates.add(it.groupValues[1]) }
        Regex("url\\(\\s*['\"]?([^'\")\\s]+)").findAll(html).forEach { candidates.add(it.groupValues[1]) }
        // The site's scripts matter offline too: style.css alone leaves
        // diagram images at natural size (they overflow the viewport);
        // script.js wraps and fits them. Cache every referenced script.
        Regex("<script[^>]*\\bsrc=['\"]?([^'\"\\s>]+)").findAll(html).forEach { candidates.add(it.groupValues[1]) }

        val host = runCatching { URI(baseUrl).host }.getOrNull() ?: return
        for (raw in candidates.take(MAX_ASSETS_PER_PAGE)) {
            val absolute = runCatching { com.cjdesign.lemon.util.PathUtils.resolveHref(raw, baseUrl) }.getOrNull() ?: continue
            val assetHost = runCatching { URI(absolute).host }.getOrNull() ?: continue // data:, relative-to-nowhere
            if (assetHost != host) continue
            if (!assetUrls.add(absolute)) continue
            // fetchBytes is cache-first: already-cached assets cost nothing.
            val bytes = client.fetchBytes(absolute) ?: continue
            fetchedUrls.add(absolute)
        }
    }

    companion object {
        /** Politeness cap on simultaneous page/asset requests. */
        private const val CONCURRENCY = 3
        /** Coroutines spawned per batch (levels can be huge on "full tree" pages). */
        private const val BATCH = 24
        /** Safety valve so a mis-parsed tree cannot crawl the whole site. */
        const val MAX_PAGES = 4000
        private const val MAX_ASSETS_PER_PAGE = 200
    }

    suspend fun crawl(
        manualPath: String,
        maxPages: Int = MAX_PAGES,
        onProgress: (Progress) -> Unit = { },
    ): Result = crawlInner(manualPath, maxPages, onProgress)
}