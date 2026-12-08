package com.example.evcarui.health

import com.example.evcarui.vehicle.VehicleModel
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Estimates battery state of health (SoH): usable capacity today ÷ capacity when new.
 *
 * Lithium-ion batteries lose capacity in two ways, plus a little extra from fast charging:
 *
 *   calendar ageing  = 1.8 % × √(age in years)
 *       (side reactions slow down as a protective layer builds up, hence the square root)
 *   cycle ageing     = 4 % × (1 − e^(−km ÷ 80 000)) + 2 % × km ÷ 160 000
 *       (a quicker early drop, then a slow linear wear)
 *   fast charging    = 1.5 % × fast-charge share × km ÷ 100 000
 *       (high-power DC charging heats the cells)
 *
 * These are rounded figures in line with published fleet data: around 5 % loss in the
 * first two years and about 10 % after 160 000 km. Real values vary by car and use.
 */
object BatteryHealthModel {

    /** Battery warranty in Malaysia for the demo car: 8 years or 160 000 km, 70 % capacity. */
    const val WARRANTY_YEARS = 8.0
    const val WARRANTY_KM = 160_000.0
    const val WARRANTY_MIN_PERCENT = 70.0

    private const val DAYS_PER_YEAR = 365.25

    fun stateOfHealth(ageDays: Double, odometerKm: Double, fastChargeShare: Double): Double {
        val years = max(0.0, ageDays) / DAYS_PER_YEAR
        val km = max(0.0, odometerKm)
        val calendar = 1.8 * sqrt(years)
        val cycling = 4.0 * (1 - exp(-km / 80_000.0)) + 2.0 * km / 160_000.0
        val fast = 1.5 * fastChargeShare.coerceIn(0.0, 1.0) * km / 100_000.0
        return (100.0 - calendar - cycling - fast).coerceIn(0.0, 100.0)
    }

    /** Equivalent full charge cycles: energy driven ÷ battery size. */
    fun equivalentCycles(odometerKm: Double, vehicle: VehicleModel): Double =
        odometerKm * vehicle.whPerKm / 1000.0 / vehicle.batteryKwh

    fun usableCapacityKwh(vehicle: VehicleModel, soh: Double): Double = vehicle.batteryKwh * soh / 100.0

    fun fullRangeKm(vehicle: VehicleModel, soh: Double): Double = vehicle.fullRangeKm * soh / 100.0

    /** Health expected at the end of the warranty, at the car's usual yearly distance. */
    fun projectedAtWarrantyEnd(ageDays: Double, odometerKm: Double, fastChargeShare: Double): Projection {
        val years = max(ageDays / DAYS_PER_YEAR, 0.1)
        val kmPerYear = odometerKm / years
        // The warranty ends at 8 years or 160 000 km, whichever comes first
        val endYears = if (kmPerYear * WARRANTY_YEARS > WARRANTY_KM) WARRANTY_KM / kmPerYear else WARRANTY_YEARS
        val endKm = minOf(kmPerYear * endYears, WARRANTY_KM)
        return Projection(endYears, endKm, stateOfHealth(endYears * DAYS_PER_YEAR, endKm, fastChargeShare))
    }

    /** Average loss per year so far. */
    fun lossPerYear(soh: Double, ageDays: Double): Double =
        if (ageDays <= 0) 0.0 else (100.0 - soh) / (ageDays / DAYS_PER_YEAR)

    data class Projection(val years: Double, val odometerKm: Double, val stateOfHealth: Double) {
        val withinWarranty: Boolean get() = stateOfHealth >= WARRANTY_MIN_PERCENT
    }

    /** "Excellent" ≥ 95 %, "Good" ≥ 90 %, "Fair" ≥ 80 %, otherwise "Worn". */
    fun grade(soh: Double): Grade = when {
        soh >= 95 -> Grade.EXCELLENT
        soh >= 90 -> Grade.GOOD
        soh >= 80 -> Grade.FAIR
        else -> Grade.WORN
    }

    enum class Grade { EXCELLENT, GOOD, FAIR, WORN }
}
