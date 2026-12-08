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

    /**
     * Distance with one decimal below 10 units (e.g. "2.4 km", "0.3 mi"),
     * whole numbers above (e.g. "23 km"). Used for distances to places.
     */
    fun formatShortDistance(km: Double, unit: DistanceUnit): String {
        val value = convertDistance(km, unit)
        val number = if (value < 10) String.format(java.util.Locale.US, "%.1f", value)
        else value.roundToInt().toString()
        return "$number ${distanceSymbol(unit)}"
    }

    /** e.g. "28°C" or "82°F" */
    fun formatTemperature(celsius: Double, unit: TemperatureUnit): String =
        "${convertTemperature(celsius, unit).roundToInt()}${temperatureSymbol(unit)}"

    /** 1 bar = 100 kPa = 14.5038 psi. */
    const val PSI_PER_BAR = 14.5037738

    fun convertPressure(bar: Double, unit: PressureUnit): Double = when (unit) {
        PressureUnit.BAR -> bar
        PressureUnit.PSI -> bar * PSI_PER_BAR
        PressureUnit.KPA -> bar * 100.0
    }

    /** e.g. "2.9 bar", "42 psi" or "290 kPa" */
    fun formatPressure(bar: Double, unit: PressureUnit): String = when (unit) {
        PressureUnit.BAR -> String.format(java.util.Locale.US, "%.1f bar", bar)
        PressureUnit.PSI -> "${convertPressure(bar, unit).roundToInt()} psi"
        PressureUnit.KPA -> "${convertPressure(bar, unit).roundToInt()} kPa"
    }
}
