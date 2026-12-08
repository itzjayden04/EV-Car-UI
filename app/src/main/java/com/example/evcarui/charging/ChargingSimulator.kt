package com.example.evcarui.charging

import kotlin.math.min

/** Battery state at a moment during a simulated session. */
data class ChargeState(
    val batteryPercent: Double,
    /** Energy added to the battery so far, in kWh. */
    val energyKwh: Double,
    /** Power at this moment, in kW. */
    val powerKw: Double,
    /** Simulated minutes since charging started. */
    val elapsedMinutes: Double,
    val reachedTarget: Boolean
)

/**
 * Simulates how an EV battery charges.
 *
 * Real batteries do not charge at a constant rate. Power is limited by the
 * charger AND the car, and DC fast charging slows down ("tapers") as the battery
 * fills to protect it:
 *
 *   DC:  full power up to 50 %, falling to 50 % power at 80 %, and 10 % at 100 %.
 *   AC:  flat (AC power is low anyway), easing off only in the last 5 %.
 *
 * Battery percentage is integrated in small time steps:
 *   Δ% = power (kW) × Δt (h) ÷ capacity (kWh) × 100
 *
 * Time runs [SPEED]× faster than real time so a demo session takes seconds.
 */
object ChargingSimulator {

    /** 1 real second = 1 simulated minute. */
    const val SPEED = 60.0

    private const val STEP_MINUTES = 0.25
    private const val MAX_MINUTES = 24 * 60.0

    /**
     * Charging power at [batteryPercent] for a charger rated [chargerKw], limited by
     * what the car accepts ([maxAcKw] / [maxDcKw]; the dashboard's car by default).
     */
    fun powerKw(
        batteryPercent: Double,
        chargerKw: Double,
        isDc: Boolean,
        maxAcKw: Double = DemoVehicle.MAX_AC_KW,
        maxDcKw: Double = DemoVehicle.MAX_DC_KW
    ): Double {
        val peak = min(chargerKw, if (isDc) maxDcKw else maxAcKw)
        val soc = batteryPercent.coerceIn(0.0, 100.0)
        val factor = if (isDc) {
            when {
                soc < 50 -> 1.0
                soc < 80 -> 1.0 - (soc - 50) / 30 * 0.5
                else -> 0.5 - (soc - 80) / 20 * 0.4
            }
        } else {
            if (soc < 95) 1.0 else 1.0 - (soc - 95) / 5 * 0.7
        }
        return peak * factor
    }

    /** State after charging for [minutes] simulated minutes (stops at the target). */
    fun simulate(
        startPercent: Double,
        targetPercent: Double,
        chargerKw: Double,
        isDc: Boolean,
        minutes: Double,
        capacityKwh: Double = DemoVehicle.BATTERY_CAPACITY_KWH,
        maxAcKw: Double = DemoVehicle.MAX_AC_KW,
        maxDcKw: Double = DemoVehicle.MAX_DC_KW
    ): ChargeState {
        var soc = startPercent
        var energy = 0.0
        var elapsed = 0.0
        val limit = min(minutes, MAX_MINUTES)

        while (elapsed < limit && soc < targetPercent) {
            val dt = min(STEP_MINUTES, limit - elapsed)
            val power = powerKw(soc, chargerKw, isDc, maxAcKw, maxDcKw)
            val gain = power * (dt / 60.0) / capacityKwh * 100.0
            if (soc + gain >= targetPercent) {
                // Finish exactly at the target: use only part of this step
                val needed = targetPercent - soc
                val fraction = if (gain > 0) needed / gain else 0.0
                energy += power * (dt * fraction / 60.0)
                elapsed += dt * fraction
                soc = targetPercent
                break
            }
            soc += gain
            energy += power * (dt / 60.0)
            elapsed += dt
        }

        return ChargeState(
            batteryPercent = soc,
            energyKwh = energy,
            powerKw = if (soc >= targetPercent) 0.0 else powerKw(soc, chargerKw, isDc, maxAcKw, maxDcKw),
            elapsedMinutes = elapsed,
            reachedTarget = soc >= targetPercent
        )
    }

    /** Simulated minutes needed to go from [startPercent] to [targetPercent]. */
    fun minutesToTarget(startPercent: Double, targetPercent: Double, chargerKw: Double, isDc: Boolean): Double =
        simulate(startPercent, targetPercent, chargerKw, isDc, MAX_MINUTES).elapsedMinutes

    /** Charging from [startPercent] to [targetPercent] in a given car (used by the route planner). */
    fun charge(
        vehicle: com.example.evcarui.vehicle.VehicleModel,
        startPercent: Double,
        targetPercent: Double,
        chargerKw: Double,
        isDc: Boolean
    ): ChargeState = simulate(
        startPercent, targetPercent, chargerKw, isDc, MAX_MINUTES,
        vehicle.batteryKwh, vehicle.maxAcKw, vehicle.maxDcKw
    )

    /** Converts simulated minutes to real milliseconds, and back. */
    // Rounded up, so that at the returned instant the simulation has fully reached its target
    fun realMillis(simulatedMinutes: Double): Long = kotlin.math.ceil(simulatedMinutes * 60_000.0 / SPEED).toLong()

    fun simulatedMinutes(realMillis: Long): Double = realMillis * SPEED / 60_000.0
}
