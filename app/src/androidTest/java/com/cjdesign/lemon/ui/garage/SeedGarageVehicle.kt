package com.cjdesign.lemon.ui.garage

import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Ignore
import org.junit.Test

/**
 * Seeds the emulator's garage with the test vehicle (and leaves it there)
 * so the offline-cache UI can be verified visually via screenshots.
 * Ignored in normal sweeps because it mutates the device's garage;
 * run explicitly with
 * -Pandroid.testInstrumentationRunnerArguments.class=...
 */
class SeedGarageVehicle {

    @Test
    @Ignore("Manual visual-verification helper; mutates the device garage")
    fun seedVehicle() {
        runBlocking {
            val dao = App.database.vehicleDao()
            dao.observeAll().first().forEach { dao.delete(it) }
            val vehicle = Vehicle(
                make = "GMC",
                year = "2005",
                model = "Canyon 2WD L4-2.8L VIN 8",
                manualPath =
                    "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208/Repair%20and%20Diagnosis/Diagrams/Electrical%20Diagrams/Cruise%20Control",
                isPrimary = true,
            )
            dao.insert(vehicle)
        }
    }
}