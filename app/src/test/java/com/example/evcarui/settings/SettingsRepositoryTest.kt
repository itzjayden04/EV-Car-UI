package com.example.evcarui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaults_onFirstLaunch() {
        val settings = SettingsRepository(context)
        assertFalse(settings.darkModeEnabled)
        assertEquals(DistanceUnit.KM, settings.distanceUnit)
        assertEquals(TemperatureUnit.CELSIUS, settings.temperatureUnit)
        assertEquals(PressureUnit.BAR, settings.pressureUnit)
        assertTrue(settings.notificationsEnabled)
        assertEquals(ChargingConnector.CCS, settings.preferredConnector)
        assertNull(settings.selectedVehicleId)
        assertFalse(settings.onboardingCompleted)
    }

    @Test
    fun values_survive_aNewRepositoryInstance() {
        SettingsRepository(context).apply {
            darkModeEnabled = true
            distanceUnit = DistanceUnit.MILES
            temperatureUnit = TemperatureUnit.FAHRENHEIT
            pressureUnit = PressureUnit.PSI
            notificationsEnabled = false
            preferredConnector = ChargingConnector.CHADEMO
            selectedVehicleId = 7L
            onboardingCompleted = true
        }

        // Simulates an app restart: a new object reading the same storage
        val reloaded = SettingsRepository(context)
        assertTrue(reloaded.darkModeEnabled)
        assertEquals(DistanceUnit.MILES, reloaded.distanceUnit)
        assertEquals(TemperatureUnit.FAHRENHEIT, reloaded.temperatureUnit)
        assertEquals(PressureUnit.PSI, reloaded.pressureUnit)
        assertFalse(reloaded.notificationsEnabled)
        assertEquals(ChargingConnector.CHADEMO, reloaded.preferredConnector)
        assertEquals(7L, reloaded.selectedVehicleId)
        assertTrue(reloaded.onboardingCompleted)

        reloaded.selectedVehicleId = null
        assertNull(SettingsRepository(context).selectedVehicleId)
    }

    @Test
    fun unknownStoredValue_fallsBackToDefault() {
        context.getSharedPreferences("EV_CAR_SETTINGS", Context.MODE_PRIVATE)
            .edit().putString("preferred_connector", "REMOVED_TYPE").commit()
        assertEquals(ChargingConnector.CCS, SettingsRepository(context).preferredConnector)
    }
}
