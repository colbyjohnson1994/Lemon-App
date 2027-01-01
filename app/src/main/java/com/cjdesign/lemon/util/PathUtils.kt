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

    /** "Honda/2005" -> "Honda%2F2005" (single nav-argument safe token).
     *  Spaces become %20 rather than '+' so the token survives any decoder. */
    fun encodeForNav(path: String): String =
        URLEncoder.encode(path.trim().trim('/'), StandardCharsets.UTF_8.name()).replace("+", "%20")

    /**
     * Navigation Compose already percent-decodes route arguments (and deep-link
     * captures) exactly once, and site paths are stored in the site's own
     * percent-encoded form ("%20", "%2F" are literal text). Decoding again
     * here would turn a "%2F" — a slash *inside* a folder name, e.g.
     * "Antilock Brakes / Traction Control Systems" — into a path separator,
     * which then breaks the rebuilt URL. So this is intentionally the identity.
     */
    fun decodeFromNav(token: String): String = token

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

    /**
     * Percent-encode a single path segment (space -> %20, comma -> %2C, ...).
     * Idempotent: a segment that already carries the site's escapes (e.g.
     * "%2F" for a slash inside a folder name) survives unchanged, while a raw
     * segment with real spaces/commas is encoded exactly once.
     */
    fun encodeSegment(segment: String): String {
        val decoded = if (segment.contains('%')) {
            URLDecoder.decode(segment, StandardCharsets.UTF_8.name())
        } else {
            segment
        }
        val encoded = URLEncoder.encode(decoded, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return encoded.replace("%7E", "~").replace("%2A", "*")
    }

    /** Human-readable label for a path segment, e.g. "Accord%20DX" -> "Accord DX". */
    fun segmentLabel(segment: String): String = URLDecoder.decode(segment, StandardCharsets.UTF_8.name())

    /**
     * Short human label for a manual path: the first few segments, decoded.
     * "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208" -> "GMC 2005 Canyon 2WD L4-2.8L VIN 8".
     */
    fun shortPathLabel(path: String): String =
        path.split('/').filter { it.isNotEmpty() }.take(4).joinToString(" ") { segmentLabel(it) }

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