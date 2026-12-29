package com.cjdesign.lemon.net

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The LEMON site serves images at extension-less directory URLs
 * (/images/DM13Q313/gm50/323261721/). The old URL-based guess mapped the
 * trailing slash to text/html, so WebView never rendered diagrams. These
 * tests lock in magic-byte detection for the real shapes on the site.
 */
class ResourceMimeTest {

    private fun bytes(vararg vals: Int) = ByteArray(vals.size) { vals[it].toByte() }

    @Test
    fun `png magic bytes win over extension-less url`() {
        val png = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(100)
        assertEquals("image/png", ResourceMime.sniff(png, "https://x.test/images/DM13Q313/gm50/323261721/"))
    }

    @Test
    fun `jpeg and gif are detected`() {
        val jpeg = bytes(0xFF, 0xD8, 0xFF, 0xE0) + ByteArray(50)
        assertEquals("image/jpeg", ResourceMime.sniff(jpeg, "https://x.test/img/diagram/"))
        val gif = bytes(0x47, 0x49, 0x46, 0x38, 0x39, 0x61) + ByteArray(50)
        assertEquals("image/gif", ResourceMime.sniff(gif, "https://x.test/img/icon/"))
    }

    @Test
    fun `svg and html are detected from text head`() {
        val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray()
        assertEquals("image/svg+xml", ResourceMime.sniff(svg, "https://x.test/icons/folder.svg"))
        val html = "<!DOCTYPE html><html><body>hi</body></html>".toByteArray()
        assertEquals("text/html", ResourceMime.sniff(html, "https://x.test/page/"))
    }

    @Test
    fun `extension fallback still works for known types`() {
        assertEquals("text/css", ResourceMime.sniff("@font-face{src:url(x)}".toByteArray(), "https://x.test/style.css"))
        assertEquals("text/javascript", ResourceMime.sniff("var x = 1;".toByteArray(), "https://x.test/script.js"))
        // Unknown extension-less, non-sniffable content falls back safely.
        assertEquals("application/octet-stream", ResourceMime.sniff(ByteArray(10), "https://x.test/mystery/"))
    }
}