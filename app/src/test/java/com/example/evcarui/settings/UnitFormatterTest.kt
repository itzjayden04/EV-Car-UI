package com.example.evcarui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormatterTest {

    @Test
    fun distance_inKilometres_isUnchanged() {
        assertEquals("320 km", UnitFormatter.formatDistance(320.0, DistanceUnit.KM))
    }

    @Test
    fun distance_inMiles_isConverted() {
        // 320 / 1.609344 = 198.84 -> 199
        assertEquals("199 mi", UnitFormatter.formatDistance(320.0, DistanceUnit.MILES))
        assertEquals(1.0, UnitFormatter.convertDistance(1.609344, DistanceUnit.MILES), 1e-12)
    }

    @Test
    fun temperature_inCelsius_isUnchanged() {
        assertEquals("28°C", UnitFormatter.formatTemperature(28.0, TemperatureUnit.CELSIUS))
    }

    @Test
    fun temperature_inFahrenheit_isConverted() {
        // 28 * 9/5 + 32 = 82.4 -> 82
        assertEquals("82°F", UnitFormatter.formatTemperature(28.0, TemperatureUnit.FAHRENHEIT))
        // Reference points
        assertEquals(32.0, UnitFormatter.convertTemperature(0.0, TemperatureUnit.FAHRENHEIT), 1e-9)
        assertEquals(212.0, UnitFormatter.convertTemperature(100.0, TemperatureUnit.FAHRENHEIT), 1e-9)
        assertEquals(-40.0, UnitFormatter.convertTemperature(-40.0, TemperatureUnit.FAHRENHEIT), 1e-9)
    }

    @Test
    fun shortDistance_hasOneDecimalBelowTen() {
        assertEquals("2.4 km", UnitFormatter.formatShortDistance(2.44, DistanceUnit.KM))
        assertEquals("0.1 km", UnitFormatter.formatShortDistance(0.09, DistanceUnit.KM))
        assertEquals("23 km", UnitFormatter.formatShortDistance(23.1, DistanceUnit.KM))
        // 10 km = 6.21 mi
        assertEquals("6.2 mi", UnitFormatter.formatShortDistance(10.0, DistanceUnit.MILES))
    }

    @Test
    fun pressure_inBarPsiAndKpa() {
        assertEquals("2.9 bar", UnitFormatter.formatPressure(2.9, PressureUnit.BAR))
        // 2.9 × 14.5038 = 42.06 -> 42 psi, the figure on a Model 3 door placard
        assertEquals("42 psi", UnitFormatter.formatPressure(2.9, PressureUnit.PSI))
        assertEquals("290 kPa", UnitFormatter.formatPressure(2.9, PressureUnit.KPA))
        assertEquals(14.5037738, UnitFormatter.convertPressure(1.0, PressureUnit.PSI), 1e-9)
    }
}
