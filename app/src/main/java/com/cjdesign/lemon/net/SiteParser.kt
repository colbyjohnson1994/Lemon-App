package com.cjdesign.lemon.net

import com.cjdesign.lemon.util.PathUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses LEMON Manuals directory pages into a native-friendly structure.
 *
 * The site is a static directory tree. Link kinds that appear:
 * - real pages: <a href="..."> links to actual directories/content pages;
 * - virtual folders: <a name="..."> links used by the site's JavaScript
 *   "split tree" to expand/collapse sections. These are NOT navigable pages
 *   (fetching them 404s), so they are used only as grouping context for
 *   the real links nested inside them;
 * - group labels: bare <a> links with no href/name at all. The generated
 *   make/year/model selection pages use these for models that have several
 *   engine variants (<li class="li-folder"><a>Model</a><ul>...</ul></li>).
 *   Links nested under such a label get the model name prefixed to their
 *   title so every row says exactly what it selects.
 *
 * Headings (h1-h6) inside the page become non-clickable header items so
 * database sections ("Database: CHARM" / "Database: LEMON") are visible
 * in the list instead of everything blending into one ambiguous pile.
 *
 * Breadcrumbs: the site's breadcrumb markup differs between versions -
 * the current instance uses <div class="breadcrumbs"> with link/text parts,
 * while stock builds plain " >> "-separated anchors inside the header.
 * Both shapes are handled.
 */
class SiteParser {

    fun parseDirectory(html: String, url: String): ParsedDirectory {
        val doc = Jsoup.parse(html, url)
        val sitePath = urlToSitePath(url)

        val breadcrumb = parseBreadcrumb(doc)

        val main = doc.selectFirst("div.main") ?: doc.body()
        val heading = doc.selectFirst("h1")?.text() ?: sitePath.substringAfterLast('/').ifEmpty { "Home" }

        // Intro text: everything before the first list/header, cleaned up.
        val intro = main.children().takeWhile { it.tagName() !in setOf("ul", "h2", "h3", "h4") }
            .joinToString(" ") { it.text() }
            .replace(Regex("\\s+"), " ")
            .trim()

        val items = mutableListOf<DirectoryItem>()
        var headerSection: String? = null
        var folderSection: String? = null // from <a name="..."> virtual folders

        fun isRealPage(child: Element): Boolean {
            val href = child.attr("href")
            return href.isNotEmpty() && !href.startsWith("http") && !href.startsWith("#") && !href.startsWith("/bundle/")
        }

        fun walk(element: Element, bareLabel: String?) {
            for (child in element.children()) {
                when (child.tagName()) {
                    "li" -> {
                        // A list item that opens with a bare label anchor is a
                        // model folder: everything nested under it belongs to
                        // that model. Nested lists inherit the label, so engine
                        // links keep their model context ("Canyon 2WD L4-2.8L").
                        val labelA = child.children().firstOrNull {
                            it.tagName() == "a" && it.attr("href").isEmpty() && it.attr("name").isEmpty()
                        }
                        val nextLabel = if (labelA != null) labelA.text().ifEmpty { null } else bareLabel
                        walk(child, nextLabel)
                    }
                    "a" -> {
                        val href = child.attr("href")
                        val name = child.attr("name")
                        if (isRealPage(child)) {
                            val rawTitle = child.text().ifEmpty { href }
                            val title = if (bareLabel != null) "$bareLabel $rawTitle" else rawTitle
                            val icon = child.selectFirst("img")?.attr("src")?.ifEmpty { null }
                            val section = headerSection ?: folderSection
                            items.add(DirectoryItem(title, hrefToSitePath(href, url), icon, section, isFolder = false, group = bareLabel))
                        } else if (name.isNotEmpty()) {
                            // Virtual "split tree" folder: not a page, but it
                            // groups the links nested under it.
                            folderSection = child.text().ifEmpty { name }
                        }
                        // Bare anchors (no href, no name) are group labels;
                        // handled by the "li" case above.
                        walk(child, bareLabel)
                    }
                    "h1", "h2", "h3", "h4", "h5", "h6" -> {
                        val text = child.text().trim()
                        if (text.isNotEmpty()) {
                            items.add(DirectoryItem(text, "", null, null, isFolder = false, isHeader = true))
                            headerSection = text
                        }
                        walk(child, bareLabel)
                    }
                    else -> walk(child, bareLabel)
                }
            }
        }
        walk(main, null)

        return ParsedDirectory(sitePath, heading, intro, breadcrumb, items)
    }

    private fun parseBreadcrumb(doc: org.jsoup.nodes.Document): List<BreadcrumbPart> {
        // Current instance markup: <div class="breadcrumbs"> ...
        val breadcrumbDoc = doc.selectFirst("div.breadcrumbs")
        if (breadcrumbDoc != null) {
            return breadcrumbDoc.children().mapNotNull { el ->
                when {
                    el.tagName() == "a" -> {
                        val href = el.attr("href")
                        // In-page anchor breadcrumbs are labels, not pages.
                        val navigable = href.isNotEmpty() && !href.startsWith("#")
                        BreadcrumbPart(el.text(), if (navigable) href else null)
                    }
                    el.hasClass("breadcrumb-current") -> BreadcrumbPart(el.text(), null)
                    else -> null
                }
            }
        }
        // Stock markup: plain anchors inside the header div ("Home >> Make >> Year").
        val header = doc.selectFirst("div.theme-colors.header") ?: return emptyList()
        return header.select("a").mapNotNull { el ->
            val href = el.attr("href")
            if (href.contains("about")) null // footer-style link, not a breadcrumb
            else BreadcrumbPart(el.text(), if (href.isEmpty()) null else href)
        }
    }

    /** Works for any instance host: strips scheme + host from an absolute URL. */
    private fun urlToSitePath(url: String): String {
        val withoutScheme = url.substringAfter("://")
        val firstSlash = withoutScheme.indexOf('/')
        return if (firstSlash < 0) "" else withoutScheme.substring(firstSlash + 1).trimEnd('/')
    }

    /** Resolves a relative href against the page URL and converts to a site path. */
    private fun hrefToSitePath(href: String, baseUrl: String): String {
        val absolute = PathUtils.resolveHref(href, baseUrl)
        return urlToSitePath(absolute)
    }
}