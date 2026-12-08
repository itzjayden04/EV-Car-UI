package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.settings.ChargingConnector

/**
 * What the user is looking for. A station matches when at least one of its
 * chargers satisfies every condition at once, so "CCS + 100 kW" never matches a
 * station whose only CCS charger is 50 kW. Empty sets mean "any".
 */
data class StationFilter(
    val connectors: Set<ChargingConnector> = emptySet(),
    val levels: Set<ChargingLevel> = emptySet(),
    val minPowerKw: Double = 0.0,
    val availableNowOnly: Boolean = false
) {
    fun matchesCharger(charger: ChargerEntity): Boolean =
        (connectors.isEmpty() || charger.connector in connectors) &&
            (levels.isEmpty() || ChargingLevel.of(charger.connector, charger.powerKw) in levels) &&
            charger.powerKw >= minPowerKw

    val isDefault: Boolean
        get() = connectors.isEmpty() && levels.isEmpty() && minPowerKw == 0.0 && !availableNowOnly
}
