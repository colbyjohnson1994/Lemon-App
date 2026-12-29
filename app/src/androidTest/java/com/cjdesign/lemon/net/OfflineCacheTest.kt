package com.cjdesign.lemon.net

import com.cjdesign.lemon.App
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mechanism test for the garage offline-cache feature, run on the emulator
 * against the live LEMON instance. Uses the small Cruise Control diagram
 * page (1 page + its image/stylesheet assets) so the crawl stays quick.
 */
class OfflineCacheTest {

    private val cruiseControlPath =
        "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208/Repair%20and%20Diagnosis/Diagrams/Electrical%20Diagrams/Cruise%20Control"

    @Test
    fun crawlerCachesPageAndAssetsAndOfflineStoreRoundTrips() = runBlocking {
        // Crawl a single small page: the page AND its referenced assets land
        // in the shared PageCache (the same cache Browse/WebView fall back to).
        val result = ManualCrawler(App.client, App.siteParser).crawl(cruiseControlPath, maxPages = 5)
        assertTrue("crawler should cache at least the page itself", result.pagesCached >= 1)
        assertTrue("the page must be in the cache", App.pageCache.hasHtml(App.client.urlFor(cruiseControlPath)))
        assertTrue(
            "at least one asset (diagram image or stylesheet) must be cached",
            result.urls.any { App.pageCache.getResource(it) != null },
        )

        // The offline marker records the crawl; status reports it as ready.
        OfflineStore.save(App.instance, cruiseControlPath, result.pagesCached, result.urls)
        val info = OfflineStore.status(App.instance, cruiseControlPath)
        assertNotNull("offline status must exist after save", info)
        assertEquals(result.pagesCached, info!!.pages)

        // Removing the offline copy deletes exactly the recorded files.
        val removed = OfflineStore.remove(App.instance, cruiseControlPath, App.pageCache)
        assertTrue("removal should delete the cached files", removed >= 1)
        assertNull("offline status must be gone after removal", OfflineStore.status(App.instance, cruiseControlPath))
        assertFalse("the page file must be deleted", App.pageCache.hasHtml(App.client.urlFor(cruiseControlPath)))
    }

    @Test
    fun crawlerStopsAtMaxPages() = runBlocking {
        // A subtree crawl with a tiny cap must stop early instead of running away.
        val result = ManualCrawler(App.client, App.siteParser).crawl(
            "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208",
            maxPages = 3,
        )
        assertTrue(result.stoppedEarly)
        assertTrue(result.pagesCached <= 3)
    }
}