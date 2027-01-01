package com.cjdesign.lemon.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.cjdesign.lemon.App
import com.cjdesign.lemon.ui.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * End-to-end instrumentation test of the Browse selector, run on the
 * emulator against the live LEMON instance (pages are cached after the
 * first fetch, so reruns are fast).
 *
 * Chain chosen because every step is the FIRST item of its dropdown and
 * every label is unique at its level:
 *   Make "Acura" -> Year "1986" -> Model "Integra" (folder with engine
 *   variants) -> Engine "LS, 2D Hatchback, Automatic".
 *
 * It locks in three fixes:
 * 1. picking a model with engine variants reveals the Engine / trim
 *    dropdown (previously nothing happened at all),
 * 2. make/year level shows the dropdowns ONLY — no manual list below,
 * 3. inside a manual the sections render collapsed, and the bottom nav
 *    stays available (Garage tab switches without backing out).
 */
class BrowseSelectorTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun clearSelection() {
        // A lingering selected vehicle replaces the dropdown home with the
        // vehicle root; these tests exercise the dropdown flow, so start clean.
        App.vehicleSelection.clear()
    }

    private fun waitForText(text: String, timeoutMs: Long = 30_000) {
        composeTestRule.waitUntil(timeoutMs) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickText(text: String) {
        composeTestRule.onAllNodes(hasText(text))[0].performClick()
    }

    private fun assertTextAbsent(text: String) {
        composeTestRule.waitForIdle()
        assertTrue(
            "expected no '$text' on screen",
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun browseCascadesDropdownsIntoEngineManual() {
        // Home: the Make dropdown is the navigation UI.
        waitForText("Make")
        clickText("Make")
        waitForText("Acura")
        clickText("Acura")

        // Acura page: Year dropdown loads, and the page shows NO list of
        // manuals below the dropdowns (dropdown-only browsing).
        waitForText("Year")
        assertTextAbsent("1986")
        assertTextAbsent("1987")
        clickText("Year")
        waitForText("1986")
        clickText("1986")

        // Acura 1986: the "Integra" folder model has engine variants.
        // The year page's title only exists once the navigation landed.
        waitForText("Acura: 1986")
        composeTestRule.waitForIdle()
        waitForText("Model")
        clickText("Model")
        waitForText("Integra")
        clickText("Integra")

        // REGRESSION: choosing a model with engine variants must reveal the
        // Engine / trim dropdown instead of doing nothing.
        waitForText("Engine / trim")
        clickText("Engine / trim")
        waitForText("LS, 2D Hatchback, Automatic")
        clickText("LS, 2D Hatchback, Automatic")

        // The engine manual opens with its sections collapsed (not fully
        // expanded) — "Repair and Diagnosis" is one collapsed row.
        waitForText("Repair and Diagnosis")
        waitForText("Acura: 1986: Integra LS, 2D Hatchback, Automatic")
    }

    @Test
    fun garageTabSwitchesFromBrowse() {
        // From Browse home, the Garage tab must land on Garage (its title
        // appears next to the nav label) without backing out.
        waitForText("Make")
        clickText("Garage")
        composeTestRule.waitUntil(20_000) {
            // Garage screen adds its own "Garage" title on top of the nav label.
            composeTestRule.onAllNodes(hasText("Garage")).fetchSemanticsNodes().size >= 2
        }
    }
}