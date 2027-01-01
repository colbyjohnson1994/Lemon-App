package com.cjdesign.lemon.vm

import com.cjdesign.lemon.App

/**
 * Site option fetchers (makes / years / models) shared by the Browse
 * selector row and the vehicle-picker dialog, so both screens see the same
 * live data without duplicating the parsing.
 */
object SiteOptions {

    suspend fun fetchMakes(): List<GarageViewModel.SiteOption> {
        val parsed = App.client.fetchDirectory("", App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { GarageViewModel.SiteOption(it.title, it.sitePath) }
    }

    /** Years, newest first — the site lists them oldest first. */
    suspend fun fetchYears(make: String): List<GarageViewModel.SiteOption> =
        sortedYearsNewestFirst(fetchRawYears(make))

    private suspend fun fetchRawYears(make: String): List<GarageViewModel.SiteOption> {
        val parsed = App.client.fetchDirectory(make, App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { GarageViewModel.SiteOption(it.title, it.sitePath) }
    }

    /** Newest-first ordering for year labels ("2005" > "1986"). */
    fun sortedYearsNewestFirst(options: List<GarageViewModel.SiteOption>): List<GarageViewModel.SiteOption> =
        options.sortedByDescending { option ->
            option.label.takeWhile { it.isDigit() }.toIntOrNull() ?: Int.MIN_VALUE
        }

    suspend fun fetchModels(make: String, year: String): List<GarageViewModel.ModelChoice> {
        val parsed = App.client.fetchDirectory("$make/$year", App.siteParser)
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        return GarageViewModel.buildModelChoices(items)
    }
}