package com.example.evcarui.health

import com.example.evcarui.vehicle.VehicleModel
import kotlin.math.abs
import kotlin.math.round

/**
 * Turns the car's readings into fault codes, like an on-board diagnostic scan,
 * and produces the demo battery readings.
 */
object HealthRules {

    /** Recommended cold pressure for the demo car (Tesla Model 3, 18-inch): 2.9 bar / 42 psi. */
    const val RECOMMENDED_BAR = 2.9

    /** TPMS warns 10 % under the recommended pressure, and urges stopping at 25 % under. */
    const val LOW_FRACTION = 0.90
    const val VERY_LOW_FRACTION = 0.75
    const val HIGH_FRACTION = 1.10

    /** Cabin filter: replace every 12 months or 20 000 km, whichever comes first. */
    const val CABIN_FILTER_MONTHS = 12
    const val CABIN_FILTER_KM = 20_000.0

    /** LFP batteries need a 100 % charge about once a week so the BMS can recalibrate. */
    const val LFP_FULL_CHARGE_DAYS = 7

    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    fun tyreStatus(pressureBar: Double, recommendedBar: Double = RECOMMENDED_BAR): TyreStatus = when {
        pressureBar < recommendedBar * VERY_LOW_FRACTION -> TyreStatus.VERY_LOW
        pressureBar < recommendedBar * LOW_FRACTION -> TyreStatus.LOW
        pressureBar > recommendedBar * HIGH_FRACTION -> TyreStatus.HIGH
        else -> TyreStatus.OK
    }

    /** The state a scan looks at. */
    data class Inputs(
        val tyres: List<TyreReading>,
        val now: Long,
        val odometerKm: Double,
        val cabinFilterReplacedAt: Long,
        val cabinFilterReplacedKm: Double,
        /** Last time the battery reached 100 %; null if never. */
        val lastFullChargeAt: Long?
    )

    /** A fault the scan found, with a short detail such as the reading. */
    data class Finding(val code: String, val detail: String)

    /** Every fault that is present now. Codes not in the result can be cleared. */
    fun scan(inputs: Inputs): List<Finding> {
        val findings = ArrayList<Finding>()
        inputs.tyres.forEach { tyre ->
            when (tyreStatus(tyre.pressureBar)) {
                TyreStatus.VERY_LOW -> findings.add(Finding(FaultCatalog.TYRE_VERY_LOW, tyre.position.name))
                TyreStatus.LOW -> findings.add(Finding(FaultCatalog.tyreLowCode(tyre.position), bar(tyre.pressureBar)))
                else -> Unit
            }
        }
        val filterMonths = (inputs.now - inputs.cabinFilterReplacedAt) / (30.44 * DAY_MILLIS)
        val filterKm = inputs.odometerKm - inputs.cabinFilterReplacedKm
        if (filterMonths >= CABIN_FILTER_MONTHS || filterKm >= CABIN_FILTER_KM) {
            findings.add(Finding(FaultCatalog.CABIN_FILTER_DUE, "${kotlin.math.round(filterMonths).toInt()}"))
        }
        val sinceFull = inputs.lastFullChargeAt?.let { (inputs.now - it) / DAY_MILLIS } ?: Long.MAX_VALUE
        if (sinceFull >= LFP_FULL_CHARGE_DAYS) {
            findings.add(Finding(FaultCatalog.LFP_CALIBRATION, if (sinceFull == Long.MAX_VALUE) "" else "$sinceFull"))
        }
        return findings.distinctBy { it.code }
    }

    /** Worst active severity decides the headline. */
    fun overall(active: List<FaultSeverity>): OverallHealth = when {
        FaultSeverity.CRITICAL in active -> OverallHealth.SERVICE
        FaultSeverity.WARNING in active -> OverallHealth.ATTENTION
        else -> OverallHealth.GOOD
    }

    /**
     * Demo battery readings for an LFP pack such as the Model 3 RWD's (106 cells in series).
     * LFP cell voltage is very flat: about 3.20 V when nearly empty to 3.35 V when full,
     * which is why the BMS needs occasional full charges to know the true charge level.
     */
    fun batteryDiagnostics(vehicle: VehicleModel, batteryPercent: Double, outsideC: Double, chargingKw: Double): BatteryDiagnostics {
        val soc = batteryPercent.coerceIn(0.0, 100.0) / 100.0
        val cell = 3.20 + 0.15 * soc
        // Cells drift apart a little; more at the ends of the charge range
        val spread = 0.008 + 0.010 * abs(soc - 0.5)
        val cells = 106
        val heating = if (chargingKw > 50) 10.0 else if (chargingKw > 0) 3.0 else 4.0
        return BatteryDiagnostics(
            chemistry = if (vehicle.id == "tesla_model_3") "LFP" else "NMC",
            cellsInSeries = cells,
            packVoltage = round(cell * cells * 10) / 10,
            cellMinVolts = cell - spread / 2,
            cellMaxVolts = cell + spread / 2,
            packTemperatureC = outsideC + heating,
            cellTemperatureSpreadC = if (chargingKw > 50) 3.5 else 1.5,
            insulationMegaohms = 3.2,
            twelveVoltVolts = 12.6
        )
    }

    private fun bar(value: Double) = String.format(java.util.Locale.US, "%.2f", value)
}
