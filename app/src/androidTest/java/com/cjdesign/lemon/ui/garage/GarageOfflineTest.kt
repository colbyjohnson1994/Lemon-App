package com.cjdesign.lemon.ui.garage

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import com.cjdesign.lemon.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/**
 * End-to-end test of the garage "Save offline" flow on the
 * emulator: seed a vehicle whose manual is one small page, watch the
 * Garage card offer the download, run it, see "Offline ready", then
 * remove the offline copy again.
 */
class GarageOfflineTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    // Small, fast manual: the Cruise Control diagram page (1 page + assets).
    private val manualPath =
        "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208/Repair%20and%20Diagnosis/Diagrams/Electrical%20Diagrams/Cruise%20Control"

    private fun waitForText(text: String, timeoutMs: Long = 60_000, substring: Boolean = false) {
        val matcher = if (substring) hasText(text, substring = true) else hasText(text)
        composeTestRule.waitUntil(timeoutMs) {
            composeTestRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun saveForOfflineCachesManualThenRemoves() {
        // Start from a clean garage so exactly one card (ours) is on screen.
        val seeded = runBlocking {
            val dao = App.database.vehicleDao()
            dao.observeAll().first().forEach { dao.delete(it) }
            val vehicle = Vehicle(
                make = "GMC",
                year = "2005",
                model = "Canyon 2WD L4-2.8L VIN 8",
                manualPath = manualPath,
            )
            // A selected vehicle would swap Browse home's dropdowns for the
            // vehicle root; start from the plain home so "Make" is visible.
            App.vehicleSelection.clear()
            vehicle.copy(id = dao.insert(vehicle))
        }

        try {
            // Browse home loads first; switch to the Garage tab.
            waitForText("Make")
            composeTestRule.onAllNodes(hasText("Garage"))[0].performClick()

            // The card offers the offline download.
            waitForText("Save offline")
            composeTestRule.onAllNodes(hasText("Save offline"))[0].performClick()

            // The crawl is small; "Offline ready" should appear promptly.
            waitForText("Offline ready", timeoutMs = 120_000, substring = true)

            // Removing the offline copy goes through a confirm dialog.
            composeTestRule.onAllNodes(hasContentDescription("Remove offline copy"))[0].performClick()
            waitForText("Remove offline copy?")
            composeTestRule.onAllNodes(hasText("Delete"))[0].performClick()

            // Back to offering the download.
            waitForText("Save offline")
        } finally {
            runBlocking { App.database.vehicleDao().delete(seeded) }
        }
    }
}
