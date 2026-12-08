package com.example.evcarui.charging

import java.math.BigDecimal
import java.math.RoundingMode

/** Cost breakdown shown on the payment summary and receipt (RM). */
data class PaymentSummary(
    val energyKwh: Double,
    val pricePerKwh: Double,
    val energyCost: Double,
    val reservationFee: Double,
    val subtotal: Double,
    val sst: Double,
    val total: Double
)

/**
 * Calculates what a session costs.
 *
 *   energy cost  = kWh × price per kWh
 *   subtotal     = energy cost + reservation fee (if the charger was reserved)
 *   SST          = 8 % service tax on the subtotal
 *   total        = subtotal + SST
 *
 * Each line is rounded to the sen (2 decimals, half-up) before it is added up,
 * the way a printed receipt would be, so the lines always add up to the total.
 */
object PaymentCalculator {

    const val RESERVATION_FEE_RM = 1.00
    const val SST_RATE = 0.08

    fun calculate(energyKwh: Double, pricePerKwh: Double, wasReserved: Boolean): PaymentSummary {
        val energyCost = sen(BigDecimal.valueOf(energyKwh) * BigDecimal.valueOf(pricePerKwh))
        val fee = if (wasReserved) sen(BigDecimal.valueOf(RESERVATION_FEE_RM)) else BigDecimal.ZERO.setScale(2)
        val subtotal = energyCost + fee
        val sst = sen(subtotal * BigDecimal.valueOf(SST_RATE))
        val total = subtotal + sst
        return PaymentSummary(
            energyKwh = energyKwh,
            pricePerKwh = pricePerKwh,
            energyCost = energyCost.toDouble(),
            reservationFee = fee.toDouble(),
            subtotal = subtotal.toDouble(),
            sst = sst.toDouble(),
            total = total.toDouble()
        )
    }

    private fun sen(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)
}
