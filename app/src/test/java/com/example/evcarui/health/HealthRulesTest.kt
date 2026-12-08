package com.example.evcarui.health

import com.example.evcarui.vehicle.VehicleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthRulesTest {

    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L

    private fun tyres(vararg bar: Double) = TyrePosition.entries.mapIndexed { i, p -> TyreReading(p, bar[i], 30.0) }

    private fun inputs(
        tyres: List<TyreReading> = tyres(2.9, 2.9, 2.9, 2.9),
        filterAgeDays: Long = 30,
        filterKm: Double = 35_000.0,
        lastFull: Long? = now - day
    ) = HealthRules.Inputs(tyres, now, 38_400.0, now - filterAgeDays * day, filterKm, lastFull)

    @Test
    fun tyreStatus_thresholds() {
        // 2.9 bar recommended: low below 2.61, very low below 2.175, high above 3.19
        assertEquals(TyreStatus.OK, HealthRules.tyreStatus(2.62))
        assertEquals(TyreStatus.LOW, HealthRules.tyreStatus(2.60))
        assertEquals(TyreStatus.VERY_LOW, HealthRules.tyreStatus(2.17))
        assertEquals(TyreStatus.HIGH, HealthRules.tyreStatus(3.2))
        assertEquals(TyreStatus.OK, HealthRules.tyreStatus(3.19))
    }

    @Test
    fun healthyCar_hasNoFindings() {
        assertTrue(HealthRules.scan(inputs()).isEmpty())
    }

    @Test
    fun lowTyre_givesItsOwnCode_withTheReading() {
        val findings = HealthRules.scan(inputs(tyres = tyres(2.9, 2.9, 2.55, 2.9)))
        assertEquals(listOf(HealthRules.Finding(FaultCatalog.TYRE_LOW_RL, "2.55")), findings)
    }

    @Test
    fun veryLowTyre_isCritical_andReportedOnce() {
        val findings = HealthRules.scan(inputs(tyres = tyres(2.0, 1.9, 2.9, 2.9)))
        assertEquals(listOf(FaultCatalog.TYRE_VERY_LOW), findings.map { it.code })
        assertEquals("FRONT_LEFT", findings.single().detail)
        assertEquals(FaultSeverity.CRITICAL, FaultCatalog.get(FaultCatalog.TYRE_VERY_LOW)!!.severity)
    }

    @Test
    fun cabinFilter_dueByTime_orByDistance() {
        assertEquals(FaultCatalog.CABIN_FILTER_DUE, HealthRules.scan(inputs(filterAgeDays = 400)).single().code)
        assertEquals("13", HealthRules.scan(inputs(filterAgeDays = 400)).single().detail)
        assertEquals(FaultCatalog.CABIN_FILTER_DUE, HealthRules.scan(inputs(filterKm = 18_000.0)).single().code)
        assertTrue(HealthRules.scan(inputs(filterAgeDays = 360, filterKm = 18_500.0)).isEmpty())
    }

    @Test
    fun lfpCalibration_afterAWeekWithoutAFullCharge() {
        assertTrue(HealthRules.scan(inputs(lastFull = now - 6 * day)).isEmpty())
        assertEquals(HealthRules.Finding(FaultCatalog.LFP_CALIBRATION, "9"), HealthRules.scan(inputs(lastFull = now - 9 * day)).single())
        assertEquals("", HealthRules.scan(inputs(lastFull = null)).single().detail)
    }

    @Test
    fun overall_isTheWorstSeverity_andNoticesDoNotCount() {
        assertEquals(OverallHealth.GOOD, HealthRules.overall(listOf(FaultSeverity.INFO)))
        assertEquals(OverallHealth.ATTENTION, HealthRules.overall(listOf(FaultSeverity.INFO, FaultSeverity.WARNING)))
        assertEquals(OverallHealth.SERVICE, HealthRules.overall(listOf(FaultSeverity.WARNING, FaultSeverity.CRITICAL)))
    }

    @Test
    fun everyCodeIsInTheCatalog_withTheRightSystem() {
        TyrePosition.entries.forEach {
            assertEquals(VehicleSystem.TYRES, FaultCatalog.get(FaultCatalog.tyreLowCode(it))!!.system)
        }
        assertEquals(FaultCatalog.all.size, FaultCatalog.all.map { it.code }.toSet().size)
        assertNotNull(FaultCatalog.get(FaultCatalog.LFP_CALIBRATION))
        assertEquals(FaultAction.FIND_CHARGER, FaultCatalog.get(FaultCatalog.LFP_CALIBRATION)!!.action)
    }

    @Test
    fun batteryDiagnostics_lfpCellsAreFlat() {
        val empty = HealthRules.batteryDiagnostics(VehicleCatalog.TESLA_MODEL_3, 0.0, 28.0, 0.0)
        val full = HealthRules.batteryDiagnostics(VehicleCatalog.TESLA_MODEL_3, 100.0, 28.0, 0.0)
        assertEquals("LFP", full.chemistry)
        // 106 × 3.20 V = 339.2 V empty, 106 × 3.35 V = 355.1 V full
        assertEquals(339.2, empty.packVoltage, 1e-9)
        assertEquals(355.1, full.packVoltage, 1e-9)
        assertEquals(13.0, full.cellSpreadMillivolts, 1e-6)
        val fastCharging = HealthRules.batteryDiagnostics(VehicleCatalog.TESLA_MODEL_3, 50.0, 28.0, 120.0)
        assertEquals(38.0, fastCharging.packTemperatureC, 1e-9)
        assertEquals(8.0, fastCharging.cellSpreadMillivolts, 1e-6)
    }
}
