package com.example.evcarui.settings

import kotlin.math.roundToInt

/**
 * Unit conversions. Values are always stored in metric (km, °C) and converted
 * only for display, so changing the setting never alters stored data.
 */
object UnitFormatter {

    /** 1 mile = 1.609344 km exactly (international mile). */
    const val KM_PER_MILE = 1.609344

    fun convertDistance(km: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KM -> km
        DistanceUnit.MILES -> km / KM_PER_MILE
    }

    fun convertTemperature(celsius: Double, unit: TemperatureUnit): Double = when (unit) {
        TemperatureUnit.CELSIUS -> celsius
        TemperatureUnit.FAHRENHEIT -> celsius * 9.0 / 5.0 + 32.0
    }

    fun distanceSymbol(unit: DistanceUnit): String = when (unit) {
        DistanceUnit.KM -> "km"
        DistanceUnit.MILES -> "mi"
    }

    fun temperatureSymbol(unit: TemperatureUnit): String = when (unit) {
        TemperatureUnit.CELSIUS -> "°C"
        TemperatureUnit.FAHRENHEIT -> "°F"
    }

    /** e.g. "320 km" or "199 mi" */
    fun formatDistance(km: Double, unit: DistanceUnit): String =
        "${convertDistance(km, unit).roundToInt()} ${distanceSymbol(unit)}"

    /** e.g. "28°C" or "82°F" */
    fun formatTemperature(celsius: Double, unit: TemperatureUnit): String =
        "${convertTemperature(celsius, unit).roundToInt()}${temperatureSymbol(unit)}"
}
