package com.cjdesign.lemon.net

import com.cjdesign.lemon.util.PathUtils
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pre-release gate: walks five make/year categories of the live LEMON
 * instance all the way down to leaf (content) pages using the exact chain
 * the app uses — sitePath -> encodeForNav -> (Navigation Compose decodes
 * the route argument once) -> decodeFromNav -> toUrl — and fails if any
 * page in those trees cannot be fetched or if a category never reaches
 * leaf pages. This is what catches broken path encoding (e.g. a folder
 * name containing "/" being re-emitted as a separator).
 */
class SiteWalkTest {

    companion object {
        private const val BASE = "https://lemon.cjdesign.page"
        private val CATEGORIES =
            listOf("GMC/2005", "Acura/1986", "Honda/2005", "Toyota/2005", "Ford/2005")
        private const val MAX_PAGES = 250
        private const val MIN_LEAVES = 25
        private const val MAX_CHILDREN_PER_PAGE = 80
    }

    /** Emulates the app's full navigation chain for one site path. */
    private fun appUrl(path: String): String {
        val token = PathUtils.encodeForNav(path)
        val afterNav = URLDecoder.decode(token, StandardCharsets.UTF_8.name())
        return PathUtils.toUrl(BASE, PathUtils.decodeFromNav(afterNav))
    }

    private fun fetchHtml(url: String): Pair<String, String> {
        // Follow redirects like OkHttp (the app's client) does; the site
        // uses 308 redirects for its "hyperlink/" cross-reference URLs.
        // Returns the HTML plus the URL actually served (children links
        // resolve against that one).
        var current = url
        var redirects = 0
        while (true) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            val code = conn.responseCode
            when (code) {
                in 301..399 -> {
                    val location = conn.getHeaderField("Location") ?: error("HTTP $code without Location for $current")
                    current = URI(current).resolve(location).toString()
                    if (++redirects > 8) error("too many redirects for $url")
                }
                else -> {
                    if (code != 200) error("HTTP $code for $current")
                    val bytes = conn.inputStream.readBytes()
                    return String(bytes, Charsets.UTF_8) to current
                }
            }
        }
    }

    @Test(timeout = 900_000)
    fun walkFiveCategoriesToLeafPagesWithNoBrokenUrls() {
        val parser = SiteParser()
        for (category in CATEGORIES) {
            // Depth-first: section pages inline their whole subtree, so a
            // wide-first walk burns the page budget on directories and never
            // reaches content pages. DFS dives to leaves quickly.
            val stack = ArrayDeque<String>()
            val queued = mutableSetOf<String>()
            val processed = mutableSetOf<String>()
            val failures = mutableListOf<String>()
            var pages = 0
            var leaves = 0
            stack.addLast(category)
            queued.add(category)
            while (stack.isNotEmpty() && pages < MAX_PAGES) {
                val path = stack.removeLast()
                if (!processed.add(path)) continue
                val url = appUrl(path)
                pages++
                val (html, servedUrl) = try {
                    fetchHtml(url)
                } catch (e: Exception) {
                    failures += "$path -> ${e.message}"
                    continue
                }
                val parsed = parser.parseDirectory(html, servedUrl)
                val children = parsed.items
                    .filter { !it.isHeader && it.sitePath.isNotEmpty() }
                    .take(MAX_CHILDREN_PER_PAGE)
                    .map { it.sitePath }
                if (children.isEmpty()) leaves++
                children.asReversed().forEach { child ->
                    if (queued.add(child)) stack.addLast(child)
                }
            }
            assertTrue(
                "category $category had unfetchable pages (broken path encoding?): $failures",
                failures.isEmpty(),
            )
            assertTrue(
                "category $category never reached leaf pages (leaves=$leaves, pages=$pages)",
                leaves >= MIN_LEAVES,
            )
        }
    }

    @Test
    fun slashInFolderNamePageIsFetchableThroughChain() {
        // Regression pin: a folder whose name contains "/" (site-encoded %2F)
        // and a leaf page whose name contains "/" must survive the nav chain.
        // The old chain decoded %2F into a separator and produced
        // ".../Antilock%20Brakes%20/%20Traction..." which 404s.
        val folderAndLeaf =
            "GMC/2005/Canyon%204WD%20L5-3.5L%20VIN%206/Repair%20and%20Diagnosis/" +
                "Brakes%20and%20Traction%20Control/Antilock%20Brakes%20%2F%20Traction%20Control%20Systems/" +
                "Acceleration%2FDeceleration%20Sensor"
        val url = appUrl(folderAndLeaf)
        assertTrue(
            "nav chain mangled the %2F escapes: $url",
            url.endsWith("Antilock%20Brakes%20%2F%20Traction%20Control%20Systems/Acceleration%2FDeceleration%20Sensor/"),
        )
        val html = fetchHtml(url).first
        assertTrue("leaf page unexpectedly empty", html.contains("<div class=\"main\"") || html.contains("<ul>"))
    }
}