package com.cjdesign.lemon.net

import com.cjdesign.lemon.util.PathUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses LEMON Manuals directory pages into a native-friendly structure.
 *
 * The site is a static directory tree: index pages list links, often nested
 * in <ul>/<li> "split tree" layout and sometimes grouped under "Database:"
 * headers. Folder links in the split tree use <a name="path/"> instead of
 * href; leaf links use href. We extract breadcrumbs, the heading, intro
 * text and every internal link with its optional section label.
 */
class SiteParser {

    fun parseDirectory(html: String, url: String): ParsedDirectory {
        val doc = Jsoup.parse(html, url)
        val sitePath = urlToSitePath(url)

        val breadcrumbDoc = doc.selectFirst("div.breadcrumbs")
        val breadcrumb = if (breadcrumbDoc != null) {
            breadcrumbDoc.children().mapNotNull { el ->
                when {
                    el.tagName() == "a" -> BreadcrumbPart(el.text(), el.attr("href").ifEmpty { null })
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
        var section: String? = null

        fun walk(element: Element) {
            for (child in element.children()) {
                when {
                    child.tagName() == "a" -> {
                        // Folder links in the "split tree" use name="path/" instead of href.
                        val href = child.attr("href").ifEmpty { child.attr("name") }
                        if (href.isNotEmpty() && !href.startsWith("http") && !href.startsWith("#") && !href.startsWith("/bundle/")) {
                            val title = child.text().ifEmpty { href }
                            val icon = child.selectFirst("img")?.attr("src")?.ifEmpty { null }
                            val isFolder = child.parent()?.let { p ->
                                p.hasClass("li-folder") || p.selectFirst("ul") != null
                            } ?: false
                            items.add(DirectoryItem(title, hrefToSitePath(href, url), icon, section, isFolder))
                        }
                        // Some links wrap nested lists; keep walking through them.
                        walk(child)
                    }
                    child.tagName() == "ul" || child.tagName() == "li" -> walk(child)
                    child.tagName() in setOf("h2", "h3", "h4") -> {
                        section = child.text()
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