package com.cjdesign.lemon.net

import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

/**
 * Minimal HTTP client for the LEMON Manuals site. Uses HttpURLConnection
 * (no extra dependencies) on the IO dispatcher, stores every successful
 * page in [PageCache], and can fall back to the cache when offline.
 */
class LemonClient(
    private val cache: PageCache,
    /** Supplies the currently configured LEMON instance base URL. */
    private val baseUrlProvider: () -> String = { com.cjdesign.lemon.util.PathUtils.DEFAULT_BASE_URL },
) {

    private val userAgent = "LemonManualsApp/1.0 (Android)"

    /** Fetch a URL over the network, following redirects. Returns the HTML
     *  and the URL actually served: the site aliases some pages through 308
     *  redirects (e.g. "hyperlink/..." cross-references), and directory
     *  pages must parse their child links against the served URL, not the
     *  alias. Cached under the requested URL. */
    suspend fun fetchWithUrl(url: String): Pair<String, String> = withContext(Dispatchers.IO) {
        var current = url
        var redirects = 0
        var result: Pair<String, String>? = null
        while (result == null && redirects <= 8) {
            val connection = URL(current).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", userAgent)
                connection.setRequestProperty("Accept-Encoding", "gzip")
                connection.connect()
                when (val code = connection.responseCode) {
                    in 200..299 -> {
                        val stream = if (connection.contentEncoding?.equals("gzip") == true) {
                            GZIPInputStream(connection.inputStream)
                        } else {
                            connection.inputStream
                        }
                        val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8))
                        val text = reader.use { it.readText() }
                        cache.putHtml(url, text)
                        result = text to current
                    }
                    in 301..399 -> {
                        val location = connection.getHeaderField("Location")
                            ?: error("HTTP $code without Location for $current")
                        current = URI(current).resolve(location).toString()
                        redirects++
                    }
                    else -> error("HTTP $code for $current")
                }
            } finally {
                connection.disconnect()
            }
        }
        result ?: error("Too many redirects for $url")
    }

    /** Fetch a URL over the network, caching the result. Throws on failure. */
    suspend fun fetch(url: String): String = fetchWithUrl(url).first

    /** Fetch a URL, preferring the network but falling back to the offline cache. */
    suspend fun fetchCached(url: String): String =
        runCatching { fetch(url) }.getOrElse { cache.getHtml(url) ?: throw it }

    /** Like [fetchCached] but also reports the URL actually served after
     *  redirects, so directory pages parse child links against the right
     *  base. The second element is null when the answer came from the cache. */
    suspend fun fetchCachedPair(url: String): Pair<String, String?> =
        runCatching { fetchWithUrl(url) }.getOrElse {
            val cached = cache.getHtml(url) ?: throw it
            cached to null
        }

    /** Fetch binary content (icons, css) with cache fallback. */
    suspend fun fetchBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val cached = cache.getResource(url)
        if (cached != null) return@withContext cached
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", userAgent)
            connection.connect()
            if (connection.responseCode in 200..299) {
                val bytes = connection.inputStream.use { it.readBytes() }
                cache.putResource(url, bytes)
                bytes
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Convenience: fetch + parse a directory page into a native-friendly tree. */
    suspend fun fetchDirectory(sitePath: String, parser: SiteParser): ParsedDirectory {
        val url = PathUtils.toUrl(baseUrlProvider(), sitePath)
        val (html, served) = fetchCachedPair(url)
        return parser.parseDirectory(html, served ?: url)
    }

    /** Fetch raw HTML of any page (content pages included). */
    suspend fun fetchPageHtml(sitePath: String): String = fetchCached(PathUtils.toUrl(baseUrlProvider(), sitePath))

    /** Absolute URL for a site path on the currently configured instance. */
    fun urlFor(sitePath: String): String = PathUtils.toUrl(baseUrlProvider(), sitePath)
}

/** Result of parsing a site directory page. */
data class BreadcrumbPart(val label: String, val url: String?)

/**
 * One node of a directory page's nested tree. The site's directory pages
 * contain their whole subtree inline, so the app can render sections
 * collapsed and expand them on demand instead of dumping everything.
 */
data class DirectoryNode(
    val title: String,
    /** Site path of the page this node opens; empty for headers/folders. */
    val sitePath: String,
    /** True for non-navigable section headers (site headings). */
    val isHeader: Boolean = false,
    val children: List<DirectoryNode> = emptyList(),
)

data class DirectoryItem(
    val title: String,
    /** Site path relative to the LEMON root, e.g. "Honda/2005". Empty for headers. */
    val sitePath: String,
    val iconUrl: String?,
    /** Optional grouping header this item appeared under (e.g. "Database: LEMON"). */
    val section: String?,
    /** True for folder links (the site's "split tree" uses <a name="..."> for collapsible folders). */
    val isFolder: Boolean,
    /** True for non-clickable section headers (site headings, model group labels). */
    val isHeader: Boolean = false,
    /** Model folder this item belongs to (e.g. "Canyon 2WD"), null for standalone pages. */
    val group: String? = null,
)

data class ParsedDirectory(
    val sitePath: String,
    val heading: String,
    val intro: String,
    val breadcrumb: List<BreadcrumbPart>,
    val items: List<DirectoryItem>,
    /** Nested tree of the page (headers, folders and leaves), for the tree UI. */
    val tree: List<DirectoryNode> = emptyList(),
    /**
     * True when the page is a directory listing (has <ul> list structure with
     * navigable links) rather than a content page. Content pages — procedures,
     * diagram pages — are rendered by the WebView even when they contain a
     * few cross-reference links; treating those as directories was the cause
     * of "diagrams show only text".
     */
    val isDirectory: Boolean = items.isNotEmpty(),
)