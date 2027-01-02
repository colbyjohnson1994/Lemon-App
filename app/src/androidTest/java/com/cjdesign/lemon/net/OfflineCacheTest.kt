package com.cjdesign.lemon.net

import com.cjdesign.lemon.App
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mechanism test for the zip-based offline download, run on the emulator.
 * Uses the on-disk store API only (no live server): status/save/remove
 * round trip, deterministic keys, and zip existence guarding the status.
 */
class OfflineCacheTest {

    private val manualPath = "GMC/2013/Yukon%20Denali%2C%20AWD"

    @Test
    fun offlineStoreRoundTrips() = runBlocking {
        assertNull(
            "no status before anything is saved",
            OfflineStore.status(App.instance, manualPath),
        )

        // Pretend a bundle download completed: zip on disk + marker.
        val zip = OfflineStore.zipFile(App.instance, manualPath)
        zip.parentFile?.mkdirs()
        zip.writeText("fake zip content")
        OfflineStore.save(App.instance, manualPath, zip.length())

        val info = OfflineStore.status(App.instance, manualPath)
        assertNotNull("offline status must exist after save", info)
        assertEquals(zip.length(), info!!.sizeBytes)

        // Removing deletes zip + marker and clears the status.
        assertTrue(OfflineStore.remove(App.instance, manualPath))
        assertFalse(zip.exists())
        assertNull(OfflineStore.status(App.instance, manualPath))
        assertFalse(OfflineStore.remove(App.instance, null))
    }

    @Test
    fun statusRequiresTheZipOnDisk() = runBlocking {
        // A stale marker without its zip must NOT report ready (cache cleared).
        val zip = OfflineStore.zipFile(App.instance, manualPath)
        val marker = java.io.File(zip.parentFile, "${OfflineStore.keyFor(manualPath)}.bundle")
        marker.parentFile?.mkdirs()
        marker.writeText("size=1\n0\n")
        try {
            assertNull("marker without zip must not report offline-ready", OfflineStore.status(App.instance, manualPath))
        } finally {
            OfflineStore.remove(App.instance, manualPath)
        }
    }

    @Test
    fun keysAreStableAndPathScoped() {
        assertEquals(
            OfflineStore.keyFor(manualPath),
            OfflineStore.keyFor(manualPath),
        )
        assertTrue(
            "different manuals must get different keys",
            OfflineStore.keyFor(manualPath) != OfflineStore.keyFor("GMC/2013/Sierra"),
        )
    }
}