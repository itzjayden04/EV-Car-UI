package com.example.evcarui.charging

/**
 * Lifecycle of a charging session:
 *
 *   RESERVED ──start──▶ CHARGING ──stop / target reached──▶ COMPLETED ──pay──▶ PAID
 *      │                                                       (awaiting payment)
 *      ├──cancel──▶ CANCELLED
 *      └──15 min──▶ EXPIRED
 *
 * Charging can also start directly, without a reservation.
 */
enum class SessionStatus {
    RESERVED, CHARGING, COMPLETED, PAID, CANCELLED, EXPIRED;

    /** Sessions that still need the user's attention; only one may exist at a time. */
    val isActive: Boolean
        get() = this == RESERVED || this == CHARGING || this == COMPLETED
}

/**
 * The dashboard's car, used by charging sessions. Its figures come from
 * [com.example.evcarui.vehicle.VehicleCatalog.TESLA_MODEL_3].
 */
object DemoVehicle {
    private val car = com.example.evcarui.vehicle.VehicleCatalog.TESLA_MODEL_3

    /** Usable battery capacity. */
    val BATTERY_CAPACITY_KWH = car.batteryKwh

    /** Highest power the car accepts from AC (on-board charger) and DC chargers. */
    val MAX_AC_KW = car.maxAcKw
    val MAX_DC_KW = car.maxDcKw

    /** Range on a full battery; 85 % gives the dashboard's original 320 km. */
    val FULL_RANGE_KM = car.fullRangeKm

    const val DEFAULT_BATTERY_PERCENT = 85.0
}

/** Simulated payment methods. No real payment is made. */
enum class PaymentMethod(val displayName: String) {
    CARD("Credit / debit card"),
    E_WALLET("E-wallet"),
    CHARGING_CREDIT("Charging credit")
}
