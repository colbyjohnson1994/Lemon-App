package com.cjdesign.lemon.net

import com.cjdesign.lemon.vm.GarageViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the model/submodel ambiguity bug: year pages list
 * models as folders with engine variants nested inside. The parser must keep
 * the model context on every engine link, and the Garage mapping must turn
 * that into model -> engine choices instead of a flat engine pile.
 *
 * Fixtures are real pages captured from a stock-structure LEMON instance.
 */
class SiteParserTest {

    private val parser = SiteParser()

    private fun loadFixture(name: String): String =
        javaClass.getResourceAsStream("/$name")!!.reader().readText()

    @Test
    fun `year page keeps model context on engine links`() {
        val html = loadFixture("gmc2005-year.html")
        val parsed = parser.parseDirectory(html, "https://example.test/GMC/2005/")

        // Database heading becomes a visible section header.
        assertTrue(parsed.items.any { it.isHeader && it.title == "Database: CHARM" })

        // Engine links carry their model name in the title AND in `group`.
        // Site paths keep the site's URL encoding (%20), as navigation uses.
        val canyon = parsed.items.first { it.title == "Canyon 2WD L4-2.8L VIN 8" }
        assertEquals("Canyon 2WD", canyon.group)
        assertEquals("GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208", canyon.sitePath)

        // The same engine under a different model must NOT collapse into it.
        val canyon4wd = parsed.items.first { it.title == "Canyon 4WD L4-2.8L VIN 8" }
        assertEquals("Canyon 4WD", canyon4wd.group)

        // Single-page models stay standalone (no folder label).
        val jimmy = parsed.items.first { it.title == "Jimmy (CANADA) V6-4.3L VIN X" }
        assertNull(jimmy.group)
    }

    @Test
    fun `models become choices with engines as children`() {
        val html = loadFixture("gmc2005-year.html")
        val parsed = parser.parseDirectory(html, "https://example.test/GMC/2005/")
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        val models = GarageViewModel.buildModelChoices(items)

        // Models, not engines, lead the list.
        assertEquals("Canyon 2WD", models.first().label)
        val canyon = models.first { it.label == "Canyon 2WD" }
        // Folder models have no page of their own until an engine is picked.
        assertNull(canyon.sitePath)
        assertEquals(listOf("L4-2.8L VIN 8", "L5-3.5L VIN 6"), canyon.engines.map { it.label })
        assertEquals("GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208", canyon.engines.first().sitePath)

        // Standalone models are their own manual root.
        val jimmy = models.first { it.label == "Jimmy (CANADA) V6-4.3L VIN X" }
        assertEquals("GMC/2005/Jimmy%20%28CANADA%29%20V6-4.3L%20VIN%20X", jimmy.sitePath)
        assertTrue(jimmy.engines.isEmpty())
    }

    @Test
    fun `duplicate engine titles across models stay separate`() {
        val html = loadFixture("gmc2005-year.html")
        val parsed = parser.parseDirectory(html, "https://example.test/GMC/2005/")
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        val models = GarageViewModel.buildModelChoices(items)

        // "L4-2.8L VIN 8" exists under both Canyon 2WD and Canyon 4WD; each
        // model keeps its own copy with the right path.
        val twoWd = models.first { it.label == "Canyon 2WD" }
        val fourWd = models.first { it.label == "Canyon 4WD" }
        assertEquals("GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208", twoWd.engines.first().sitePath)
        assertEquals("GMC/2005/Canyon%204WD%20L4-2.8L%20VIN%208", fourWd.engines.first().sitePath)
    }

    @Test
    fun `models carry their database and sort CHARM before LEMON`() {
        val html = loadFixture("gmc2005-year.html")
        val parsed = parser.parseDirectory(html, "https://example.test/GMC/2005/")
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        val models = GarageViewModel.buildModelChoices(items)

        // Every model knows which database section it came from.
        assertTrue(models.all { it.database == "CHARM" || it.database == "LEMON" })

        // CHARM models lead the list, LEMON follows — even though the page's
        // first LEMON model ("Cab & Chassis Sierra") would otherwise sort
        // alphabetically before several CHARM models.
        val firstLemon = models.indexOfFirst { it.database == "LEMON" }
        assertTrue(firstLemon > 0)
        assertTrue(models.take(firstLemon).all { it.database == "CHARM" })

        // Alphabetical within each database group.
        val charmLabels = models.filter { it.database == "CHARM" }.map { it.label }
        assertEquals(charmLabels.sorted(), charmLabels)
        val lemonLabels = models.filter { it.database == "LEMON" }.map { it.label }
        assertEquals(lemonLabels.sorted(), lemonLabels)

        // Spot-check: the fixture's LEMON-only models are tagged LEMON.
        assertEquals("LEMON", models.first { it.label == "Yukon XL" }.database)
        assertEquals("CHARM", models.first { it.label == "Canyon 2WD" }.database)
    }

    @Test
    fun `directory pages are classified as directories`() {
        val parsed = parser.parseDirectory(loadFixture("gmc2005-year.html"), "https://example.test/GMC/2005/")
        assertTrue(parsed.isDirectory)
    }

    @Test
    fun `content page with cross-reference links is not a directory`() {
        // Real capture: the GMC Canyon "Cruise Control" electrical diagram page.
        // It has breadcrumb links and one diagram image but NO list structure.
        // The old "has items -> directory" rule misrouted it into the text-only
        // tree view and the diagram image was lost ("nothing shown, just text").
        val html = loadFixture("content-page-cruise-control.html")
        val parsed = parser.parseDirectory(
            html,
            "https://example.test/GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208/Repair%20and%20Diagnosis/Diagrams/Electrical%20Diagrams/Cruise%20Control/",
        )
        assertFalse(parsed.isDirectory)
        // The page really does carry its diagram — the WebView must show it.
        assertTrue(html.contains("oxe-image"))
    }

    @Test
    fun `tree keeps models collapsed with engines as children`() {
        val html = loadFixture("gmc2005-year.html")
        val parsed = parser.parseDirectory(html, "https://example.test/GMC/2005/")

        // Top level: the database header, then models as folders (no page of
        // their own) or standalone leaves — never a flat engine pile.
        val tree = parsed.tree
        assertTrue(tree.any { it.isHeader && it.title == "Database: CHARM" })
        val canyon = tree.first { !it.isHeader && it.title == "Canyon 2WD" }
        assertEquals("", canyon.sitePath)
        assertEquals(listOf("Canyon 2WD L4-2.8L VIN 8", "Canyon 2WD L5-3.5L VIN 6"), canyon.children.map { it.title })
        assertEquals("GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208", canyon.children.first().sitePath)

        // Standalone models are leaves in the tree.
        val jimmy = tree.first { !it.isHeader && it.title.startsWith("Jimmy") }
        assertTrue(jimmy.children.isEmpty())
        assertTrue(jimmy.sitePath.isNotEmpty())
    }
}