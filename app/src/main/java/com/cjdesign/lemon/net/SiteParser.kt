package com.cjdesign.lemon.net

import com.cjdesign.lemon.util.PathUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses LEMON Manuals directory pages into a native-friendly structure.
 *
 * The site is a static directory tree. Two link kinds appear:
 * - real pages: <a href="..."> links to actual directories/content pages;
 * - virtual folders: <a name="..."> links used by the site's JavaScript
 *   "split tree" to expand/collapse sections. These are NOT navigable pages
 *   (fetching them 404s), so they are used only as grouping context for the
 *   real links nested inside them.
 *
 * Breadcrumb parts may also be in-page anchors ("#Section/"); those are kept
 * as labels but marked non-navigable.
 */
class SiteParser {

    fun parseDirectory(html: String, url: String): ParsedDirectory {
        val doc = Jsoup.parse(html, url)
        val sitePath = urlToSitePath(url)

        val breadcrumbDoc = doc.selectFirst("div.breadcrumbs")
        val breadcrumb = if (breadcrumbDoc != null) {
            breadcrumbDoc.children().mapNotNull { el ->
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
        } else emptyList()

        val main = doc.selectFirst("div.main") ?: doc.body()
        val heading = doc.selectFirst("h1")?.text() ?: sitePath.substringAfterLast('/').ifEmpty { "Home" }

        // Intro text: everything before the first list/header, cleaned up.
        val intro = main.children().takeWhile { it.tagName() !in setOf("ul", "h2", "h3", "h4") }
            .joinToString(" ") { it.text() }
            .replace(Regex("\\s+"), " ")
            .trim()

        val items = mutableListOf<DirectoryItem>()
        var headerSection: String? = null
        var folderSection: String? = null

        fun walk(element: Element) {
            for (child in element.children()) {
                when {
                    child.tagName() == "a" -> {
                        val href = child.attr("href")
                        val name = child.attr("name")
                        if (href.isNotEmpty() && !href.startsWith("http") && !href.startsWith("#") && !href.startsWith("/bundle/")) {
                            // Real, navigable page.
                            val title = child.text().ifEmpty { href }
                            val icon = child.selectFirst("img")?.attr("src")?.ifEmpty { null }
                            val section = headerSection ?: folderSection
                            items.add(DirectoryItem(title, hrefToSitePath(href, url), icon, section, isFolder = false))
                        } else if (name.isNotEmpty()) {
                            // Virtual "split tree" folder: not a page, but it
                            // groups the links nested under it.
                            folderSection = child.text().ifEmpty { name }
                        }
                        walk(child)
                    }
                    child.tagName() == "ul" || child.tagName() == "li" -> walk(child)
                    child.tagName() in setOf("h2", "h3", "h4") -> {
                        headerSection = child.text()
                        walk(child)
                    }
                    else -> walk(child)
                }
            }
        }
        walk(main)

        return ParsedDirectory(sitePath, heading, intro, breadcrumb, items)
    }

    /** "https://lemon.cjdesign.page/Honda/2005/" -> "Honda/2005" */
    private fun urlToSitePath(url: String): String {
        val base = PathUtils.BASE_URL
        return url.removePrefix("$base/").trimEnd('/')
    }

    /** Resolves a relative href against the page URL and converts to a site path. */
    private fun hrefToSitePath(href: String, baseUrl: String): String {
        val absolute = PathUtils.resolveHref(href, baseUrl)
        return urlToSitePath(absolute)
    }
}