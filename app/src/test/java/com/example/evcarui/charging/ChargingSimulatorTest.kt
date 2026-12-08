package com.example.evcarui.charging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingSimulatorTest {

    @Test
    fun power_isLimitedByCarAndCharger() {
        // 250 kW charger, but the car accepts at most 170 kW DC
        assertEquals(170.0, ChargingSimulator.powerKw(20.0, 250.0, isDc = true), 1e-9)
        // 50 kW charger limits a 170 kW car
        assertEquals(50.0, ChargingSimulator.powerKw(20.0, 50.0, isDc = true), 1e-9)
        // 22 kW AC charger, but the on-board charger is 11 kW
        assertEquals(11.0, ChargingSimulator.powerKw(20.0, 22.0, isDc = false), 1e-9)
    }

    @Test
    fun dcPower_tapersAsBatteryFills() {
        assertEquals(100.0, ChargingSimulator.powerKw(49.0, 100.0, true), 1e-9)
        assertEquals(75.0, ChargingSimulator.powerKw(65.0, 100.0, true), 1e-9)
        assertEquals(50.0, ChargingSimulator.powerKw(80.0, 100.0, true), 1e-9)
        assertEquals(10.0, ChargingSimulator.powerKw(100.0, 100.0, true), 1e-9)
    }

    @Test
    fun constantPower_matchesHandCalculation() {
        // AC 11 kW, 60 kWh battery, below 95 %: 11 kW for 60 min = 11 kWh = 18.33 %
        val state = ChargingSimulator.simulate(20.0, 90.0, 11.0, isDc = false, minutes = 60.0)
        assertEquals(11.0, state.energyKwh, 1e-6)
        assertEquals(20.0 + 11.0 / 60.0 * 100.0, state.batteryPercent, 1e-6)
        assertFalse(state.reachedTarget)
    }

    @Test
    fun energyAdded_matchesBatteryGain() {
        // Conservation: kWh added = Δ% × capacity
        val state = ChargingSimulator.simulate(10.0, 80.0, 150.0, isDc = true, minutes = 15.0)
        assertEquals((state.batteryPercent - 10.0) / 100.0 * DemoVehicle.BATTERY_CAPACITY_KWH, state.energyKwh, 1e-6)
    }

    @Test
    fun stopsExactlyAtTarget() {
        val state = ChargingSimulator.simulate(50.0, 80.0, 50.0, isDc = true, minutes = 600.0)
        assertTrue(state.reachedTarget)
        assertEquals(80.0, state.batteryPercent, 1e-9)
        assertEquals(18.0, state.energyKwh, 1e-6) // 30 % of 60 kWh
        assertEquals(0.0, state.powerKw, 0.0)
        assertTrue(state.elapsedMinutes < 600.0)
    }

    @Test
    fun dcTo80_isMuchFasterThanAc_andTheLast20PercentIsSlow() {
        val dc = ChargingSimulator.minutesToTarget(20.0, 80.0, 150.0, isDc = true)
        val ac = ChargingSimulator.minutesToTarget(20.0, 80.0, 22.0, isDc = false)
        val dcLast20 = ChargingSimulator.minutesToTarget(80.0, 100.0, 150.0, isDc = true)
        assertTrue("DC 20→80 took $dc min", dc in 15.0..30.0)
        assertTrue("AC 20→80 took $ac min", ac in 180.0..200.0) // 36 kWh / 11 kW ≈ 196 min
        assertTrue(dcLast20 > dc) // tapering: 20 % at the top takes longer than 60 % in the middle
    }

    @Test
    fun timeConversion_isSixtyTimesFaster() {
        assertEquals(1_000L, ChargingSimulator.realMillis(1.0)) // 1 simulated minute = 1 real second
        assertEquals(30.0, ChargingSimulator.simulatedMinutes(30_000L), 1e-9)
    }
}
