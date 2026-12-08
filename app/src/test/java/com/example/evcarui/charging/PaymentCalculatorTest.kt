package com.example.evcarui.charging

import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentCalculatorTest {

    @Test
    fun withoutReservation() {
        // 30 kWh × RM 1.20 = RM 36.00; SST 8 % = RM 2.88; total RM 38.88
        val s = PaymentCalculator.calculate(30.0, 1.20, wasReserved = false)
        assertEquals(36.00, s.energyCost, 1e-9)
        assertEquals(0.00, s.reservationFee, 1e-9)
        assertEquals(2.88, s.sst, 1e-9)
        assertEquals(38.88, s.total, 1e-9)
    }

    @Test
    fun withReservation_feeIsTaxedToo() {
        // 10 kWh × RM 0.90 = 9.00; + 1.00 fee = 10.00; SST 0.80; total 10.80
        val s = PaymentCalculator.calculate(10.0, 0.90, wasReserved = true)
        assertEquals(1.00, s.reservationFee, 1e-9)
        assertEquals(10.00, s.subtotal, 1e-9)
        assertEquals(0.80, s.sst, 1e-9)
        assertEquals(10.80, s.total, 1e-9)
    }

    @Test
    fun linesAreRoundedToTheSen_andAlwaysAddUp() {
        // 12.345 kWh × 1.50 = 18.5175 → 18.52; SST 1.4816 → 1.48; total 20.00
        val s = PaymentCalculator.calculate(12.345, 1.50, wasReserved = false)
        assertEquals(18.52, s.energyCost, 1e-9)
        assertEquals(1.48, s.sst, 1e-9)
        assertEquals(20.00, s.total, 1e-9)
        assertEquals(s.total, s.subtotal + s.sst, 1e-9)
    }

    @Test
    fun zeroEnergy_onlyReservationFee() {
        val s = PaymentCalculator.calculate(0.0, 1.20, wasReserved = true)
        assertEquals(1.08, s.total, 1e-9)
    }
}
