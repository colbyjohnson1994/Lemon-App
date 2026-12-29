package com.cjdesign.lemon.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Navigation Compose percent-decodes route arguments once between
 * encodeForNav and decodeFromNav; these tests emulate that step so the
 * whole chain is covered.
 */
private fun navTokenToPath(token: String): String =
    URLDecoder.decode(token, Charsets.UTF_8.name())

class PathUtilsTest {

    @Test
    fun slashInsideFolderNameSurvivesNavRoundTrip() {
        // The site encodes a slash inside a folder name as %2F (e.g.
        // "Antilock Brakes / Traction Control Systems"). The nav chain must
        // reproduce that escape exactly; decoding it into a raw separator
        // produced URLs like ".../Antilock%20Brakes%20/%20Traction...".
        val sitePath =
            "GMC/2005/Canyon%204WD%20L5-3.5L%20VIN%206/Brakes%20and%20Traction%20Control/" +
                "Antilock%20Brakes%20%2F%20Traction%20Control%20Systems"
        val url = PathUtils.toUrl(
            "https://host.example",
            PathUtils.decodeFromNav(navTokenToPath(PathUtils.encodeForNav(sitePath))),
        )
        assertEquals(
            "https://host.example/GMC/2005/Canyon%204WD%20L5-3.5L%20VIN%206/" +
                "Brakes%20and%20Traction%20Control/" +
                "Antilock%20Brakes%20%2F%20Traction%20Control%20Systems/",
            url,
        )
    }

    @Test
    fun rawSegmentsAreEncodedExactlyOnce() {
        val url = PathUtils.toUrl("https://host.example", "Honda/2005/Accord DX")
        assertEquals("https://host.example/Honda/2005/Accord%20DX/", url)
    }

    @Test
    fun encodeSegmentIsIdempotent() {
        val once = PathUtils.encodeSegment("Brakes and Traction Control")
        assertEquals(once, PathUtils.encodeSegment(once))
        val escaped = PathUtils.encodeSegment("Antilock Brakes %2F Traction Control Systems")
        assertEquals(escaped, PathUtils.encodeSegment(escaped))
    }

    @Test
    fun segmentLabelDecodesSiteEscapes() {
        assertEquals(
            "Antilock Brakes / Traction Control Systems",
            PathUtils.segmentLabel("Antilock%20Brakes%20%2F%20Traction%20Control%20Systems"),
        )
    }
}