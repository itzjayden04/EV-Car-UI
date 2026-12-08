package com.example.evcarui.health

import com.example.evcarui.vehicle.VehicleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHealthModelTest {

    private val model3 = VehicleCatalog.TESLA_MODEL_3

    @Test
    fun newCar_isAt100() {
        assertEquals(100.0, BatteryHealthModel.stateOfHealth(0.0, 0.0, 0.5), 1e-9)
    }

    @Test
    fun demoCar_twoYears38400km_isAbout95() {
        // 100 − 1.8·√2 − (4·(1 − e^−0.48) + 2·0.24) − 1.5·0.3·0.384 = 95.28
        assertEquals(95.278, BatteryHealthModel.stateOfHealth(730.0, 38_400.0, 0.3), 1e-3)
    }

    @Test
    fun moreAgeDistanceOrFastCharging_meansLowerHealth() {
        val base = BatteryHealthModel.stateOfHealth(730.0, 38_400.0, 0.3)
        assertTrue(BatteryHealthModel.stateOfHealth(1095.0, 38_400.0, 0.3) < base)
        assertTrue(BatteryHealthModel.stateOfHealth(730.0, 60_000.0, 0.3) < base)
        assertTrue(BatteryHealthModel.stateOfHealth(730.0, 38_400.0, 0.9) < base)
    }

    @Test
    fun degradation_slowsDownWithAge() {
        val firstYear = 100 - BatteryHealthModel.stateOfHealth(365.25, 20_000.0, 0.3)
        val fifthYear = BatteryHealthModel.stateOfHealth(4 * 365.25, 80_000.0, 0.3) -
            BatteryHealthModel.stateOfHealth(5 * 365.25, 100_000.0, 0.3)
        assertTrue("first $firstYear, fifth $fifthYear", fifthYear < firstYear / 2)
    }

    @Test
    fun capacityRangeAndCycles_followHealth() {
        assertEquals(54.0, BatteryHealthModel.usableCapacityKwh(model3, 90.0), 1e-9)
        assertEquals(model3.fullRangeKm * 0.9, BatteryHealthModel.fullRangeKm(model3, 90.0), 1e-9)
        // 38 400 km × 159.6 Wh/km = 6 128 kWh ÷ 60 kWh = 102 cycles
        assertEquals(102.13, BatteryHealthModel.equivalentCycles(38_400.0, model3), 0.01)
    }

    @Test
    fun warranty_endsAt8Years_forAverageDriving() {
        val p = BatteryHealthModel.projectedAtWarrantyEnd(730.0, 38_400.0, 0.3)
        assertEquals(8.0, p.years, 1e-9)
        assertEquals(153_705.0, p.odometerKm, 1.0)
        assertEquals(88.88, p.stateOfHealth, 0.01)
        assertTrue(p.withinWarranty)
    }

    @Test
    fun warranty_endsAt160000km_forHighMileage() {
        // 30 000 km a year reaches 160 000 km after 5.33 years
        val p = BatteryHealthModel.projectedAtWarrantyEnd(365.25 * 2, 60_000.0, 1.0)
        assertEquals(5.333, p.years, 1e-3)
        assertEquals(160_000.0, p.odometerKm, 1e-6)
        assertEquals(87.98, p.stateOfHealth, 0.01)
    }

    @Test
    fun grades_andLossPerYear() {
        assertEquals(BatteryHealthModel.Grade.EXCELLENT, BatteryHealthModel.grade(95.0))
        assertEquals(BatteryHealthModel.Grade.GOOD, BatteryHealthModel.grade(94.9))
        assertEquals(BatteryHealthModel.Grade.FAIR, BatteryHealthModel.grade(80.0))
        assertEquals(BatteryHealthModel.Grade.WORN, BatteryHealthModel.grade(79.9))
        assertEquals(2.5, BatteryHealthModel.lossPerYear(95.0, 730.5), 1e-9)
        assertEquals(0.0, BatteryHealthModel.lossPerYear(100.0, 0.0), 0.0)
    }
}
