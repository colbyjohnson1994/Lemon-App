package com.cjdesign.lemon.net

import java.nio.charset.StandardCharsets

/**
 * MIME detection for WebView subresources.
 *
 * The LEMON site serves images at extension-less directory URLs like
 * /images/DM13Q313/gm50/323261721/ — the trailing slash makes URL-based
 * guessing ("ends with / => text/html") wrong, so images were delivered to
 * the WebView as HTML and never rendered. Detection order:
 * 1. magic bytes (authoritative for binaries),
 * 2. text-head heuristics (svg/html),
 * 3. URL extension as a last resort.
 */
object ResourceMime {

    fun sniff(bytes: ByteArray, url: String): String {
        if (bytes.isEmpty()) return fromUrl(url)
        val b = bytes
        fun at(i: Int): Int = if (i < b.size) b[i].toInt() and 0xFF else -1
        // PNG
        if (at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47) return "image/png"
        // JPEG
        if (at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF) return "image/jpeg"
        // GIF
        if (at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x38) return "image/gif"
        // WEBP (RIFF....WEBP)
        if (at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 &&
            at(8) == 0x57 && at(9) == 0x45 && at(10) == 0x42 && at(11) == 0x50
        ) return "image/webp"

        val headBytes = if (b.size <= 128) b else b.copyOfRange(0, 128)
        val head = String(headBytes, StandardCharsets.UTF_8).trimStart()
        if (head.startsWith("<")) {
            val lower = head.lowercase()
            if (lower.contains("<svg") || lower.contains("<?xml")) return "image/svg+xml"
            if (lower.contains("<!doctype html") || lower.contains("<html")) return "text/html"
        }
        return fromUrl(url)
    }

    /** Extension-based fallback; extension-less URLs default to octet-stream. */
    private fun fromUrl(url: String): String = when {
        url.endsWith(".css") -> "text/css"
        url.endsWith(".js") -> "text/javascript"
        url.endsWith(".svg") -> "image/svg+xml"
        url.endsWith(".png") -> "image/png"
        url.endsWith(".jpg") || url.endsWith(".jpeg") -> "image/jpeg"
        url.endsWith(".gif") -> "image/gif"
        url.endsWith(".webp") -> "image/webp"
        url.endsWith(".html") -> "text/html"
        else -> "application/octet-stream"
    }
}