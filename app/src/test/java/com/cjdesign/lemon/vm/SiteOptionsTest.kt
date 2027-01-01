package com.cjdesign.lemon.vm

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteOptionsTest {

    private fun opt(label: String) = GarageViewModel.SiteOption(label, "make/$label/path")

    @Test
    fun `years sort newest first`() {
        val input = listOf(opt("1986"), opt("2005"), opt("1998"), opt("2013"), opt("1970"))
        val sorted = SiteOptions.sortedYearsNewestFirst(input)
        assertEquals(
            listOf("2013", "2005", "1998", "1986", "1970"),
            sorted.map { it.label },
        )
    }

    @Test
    fun `non numeric labels sort last but keep relative order`() {
        val input = listOf(opt("Unknown year"), opt("2005"), opt("All Models"))
        val sorted = SiteOptions.sortedYearsNewestFirst(input)
        assertEquals("2005", sorted.first().label)
    }
}