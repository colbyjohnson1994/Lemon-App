package com.cjdesign.lemon.util

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Helpers for turning LEMON Manuals site paths (which contain spaces, commas
 * and other characters that must be percent-encoded in URLs) into something
 * safe to pass through Navigation arguments and back.
 */
object PathUtils {
    /** Default LEMON instance; users can point the app at another one in Settings. */
    const val DEFAULT_BASE_URL = "https://lemon.cjdesign.page"

    /** "Honda/2005" -> "Honda%2F2005" (single nav-argument safe token). */
    fun encodeForNav(path: String): String =
        URLEncoder.encode(path.trim().trim('/'), StandardCharsets.UTF_8.name())

    fun decodeFromNav(token: String): String = URLDecoder.decode(token, StandardCharsets.UTF_8.name())

    /** Builds an absolute URL for a site path against the configured instance. */
    fun toUrl(baseUrl: String, path: String): String {
        val clean = path.trim().trim('/')
        val base = baseUrl.trimEnd('/')
        if (clean.isEmpty()) return "$base/"
        val encoded = clean.split('/').joinToString("/") { encodeSegment(it) }
        return "$base/$encoded/"
    }

    /** "https://host/Honda/2005/" -> "Honda/2005" for any base URL. */
    fun urlToSitePath(baseUrl: String, url: String): String {
        val base = baseUrl.trimEnd('/')
        return url.removePrefix("$base/").trimEnd('/')
    }

    /** Resolves an href (possibly relative like "../Foo/" or "/icons/x.svg") against a base URL. */
    fun resolveHref(href: String, baseUrl: String): String {
        return try {
            URI(baseUrl).resolve(href).toString()
        } catch (_: Exception) {
            baseUrl
        }
    }

    /** Percent-encode a single path segment (space -> %20, comma -> %2C, ...). */
    fun encodeSegment(segment: String): String {
        val encoded = URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return encoded.replace("%7E", "~").replace("%2A", "*")
    }

    /** Human-readable label for a path segment, e.g. "Accord%20DX" -> "Accord DX". */
    fun segmentLabel(segment: String): String = URLDecoder.decode(segment, StandardCharsets.UTF_8.name())

    /**
     * Normalizes a user-entered LEMON instance URL: trims, adds https:// when
     * no scheme is given, and keeps only scheme + host (an instance always
     * serves manuals at its root). Null when the input is unusable.
     */
    fun normalizeInstanceUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val hostPart = withScheme.substringAfter("://").substringBefore('/')
        if (hostPart.isEmpty() || !hostPart.contains(".")) return null
        return "${withScheme.substringBefore("://")}://$hostPart"
    }
}