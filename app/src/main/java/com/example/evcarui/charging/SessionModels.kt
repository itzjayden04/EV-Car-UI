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
 * The demo vehicle shown on the dashboard. A later phase (vehicle selection)
 * will replace these constants with data from the Vehicle table.
 */
object DemoVehicle {
    /** Usable battery capacity. */
    const val BATTERY_CAPACITY_KWH = 60.0

    /** Highest power the car accepts from AC (on-board charger) and DC chargers. */
    const val MAX_AC_KW = 11.0
    const val MAX_DC_KW = 170.0

    /** Range on a full battery; 85 % gives the dashboard's original 320 km. */
    const val FULL_RANGE_KM = 376.0

    const val DEFAULT_BATTERY_PERCENT = 85.0
}

/** Simulated payment methods. No real payment is made. */
enum class PaymentMethod(val displayName: String) {
    CARD("Credit / debit card"),
    E_WALLET("E-wallet"),
    CHARGING_CREDIT("Charging credit")
}
