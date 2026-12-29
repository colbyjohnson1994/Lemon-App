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
    const val BASE_URL = "https://lemon.cjdesign.page"

    /** "Honda/2005" -> "Honda%2F2005" (single nav-argument safe token). */
    fun encodeForNav(path: String): String =
        URLEncoder.encode(path.trim().trim('/'), StandardCharsets.UTF_8.name())

    fun decodeFromNav(token: String): String = URLDecoder.decode(token, StandardCharsets.UTF_8.name())

    /** Builds an absolute URL for a site path, encoding each segment. */
    fun toUrl(path: String): String {
        val clean = path.trim().trim('/')
        if (clean.isEmpty()) return "$BASE_URL/"
        val encoded = clean.split('/').joinToString("/") { encodeSegment(it) }
        return "$BASE_URL/$encoded/"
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
}