package com.example.evcarui.charging

import com.example.evcarui.settings.ChargingConnector

/** Live state of one charger (one plug / bay). */
enum class ChargerStatus { AVAILABLE, OCCUPIED, OUT_OF_SERVICE }

/**
 * Charging levels, defined by power and current type:
 * Level 1 = slow AC (up to 3.7 kW), Level 2 = AC above 3.7 kW, DC Fast = any DC charger.
 */
enum class ChargingLevel(val displayName: String) {
    LEVEL_1("Level 1"),
    LEVEL_2("Level 2"),
    DC_FAST("DC Fast");

    companion object {
        fun of(connector: ChargingConnector, powerKw: Double): ChargingLevel = when {
            connector.isDc -> DC_FAST
            powerKw <= 3.7 -> LEVEL_1
            else -> LEVEL_2
        }
    }
}

/** Type 2 is an AC connector in Malaysia; the others are DC fast-charging standards. */
val ChargingConnector.isDc: Boolean
    get() = this != ChargingConnector.TYPE_2

/** Overall availability of a station, used for the coloured badge and map marker. */
enum class StationAvailability {
    /** At least one charger is free right now. */
    AVAILABLE,

    /** Every working charger is in use; you may have to wait. */
    BUSY,

    /** No working chargers (all out of service). */
    UNAVAILABLE
}
