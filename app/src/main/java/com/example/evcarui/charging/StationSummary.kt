package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingStationEntity
import com.example.evcarui.data.StationWithChargers
import com.example.evcarui.settings.ChargingConnector

/**
 * Everything the station list, map and details screen show about one station.
 * Counts, prices and wait times refer to the chargers matching the active filter.
 */
data class StationSummary(
    val station: ChargingStationEntity,
    /** Chargers matching the filter, with effective statuses. */
    val chargers: List<ChargerEntity>,
    val distanceKm: Double,
    val availability: StationAvailability,
    val availableCount: Int,
    val totalCount: Int,
    val maxPowerKw: Double,
    val minPricePerKwh: Double,
    val connectors: Set<ChargingConnector>,
    val levels: Set<ChargingLevel>,
    /** Estimated wait in minutes; null when no working charger exists. */
    val waitMinutes: Int?,
    val isOpenNow: Boolean
)

object StationSummaries {

    /**
     * Applies [filter], computes availability and wait times, and sorts by
     * distance from [location]. Stations with no matching charger are left out.
     */
    fun build(
        stations: List<StationWithChargers>,
        location: LatLng,
        filter: StationFilter,
        now: Long,
        minuteOfDay: Int
    ): List<StationSummary> = stations.mapNotNull { item ->
        summarize(item, location, filter, now, minuteOfDay)
    }.filter { summary ->
        !filter.availableNowOnly ||
            (summary.availability == StationAvailability.AVAILABLE && summary.isOpenNow)
    }.sortedBy { it.distanceKm }

    /** Summary of one station, or null if none of its chargers match [filter]. */
    fun summarize(
        item: StationWithChargers,
        location: LatLng,
        filter: StationFilter,
        now: Long,
        minuteOfDay: Int
    ): StationSummary? {
        val chargers = item.chargers
            .filter(filter::matchesCharger)
            .map { QueueEstimator.effectiveStatus(it, now) }
            .sortedWith(compareByDescending<ChargerEntity> { it.powerKw }.thenBy { it.id })
        if (chargers.isEmpty()) return null

        val station = item.station
        val available = chargers.count { it.status == ChargerStatus.AVAILABLE }
        val working = chargers.count { it.status != ChargerStatus.OUT_OF_SERVICE }

        return StationSummary(
            station = station,
            chargers = chargers,
            distanceKm = GeoMath.distanceKm(location, LatLng(station.latitude, station.longitude)),
            availability = when {
                available > 0 -> StationAvailability.AVAILABLE
                working > 0 -> StationAvailability.BUSY
                else -> StationAvailability.UNAVAILABLE
            },
            availableCount = available,
            totalCount = chargers.size,
            maxPowerKw = chargers.maxOf { it.powerKw },
            minPricePerKwh = chargers.minOf { it.pricePerKwh },
            connectors = chargers.map { it.connector }.toSortedSet(),
            levels = chargers.map { ChargingLevel.of(it.connector, it.powerKw) }.toSortedSet(),
            waitMinutes = QueueEstimator.estimateWaitMinutes(chargers, station.queueLength, now),
            isOpenNow = isOpen(station, minuteOfDay)
        )
    }

    /** True if the station is open at [minuteOfDay] (0..1439). Handles hours past midnight. */
    fun isOpen(station: ChargingStationEntity, minuteOfDay: Int): Boolean {
        val opens = station.opensAtMinute ?: return true
        val closes = station.closesAtMinute ?: return true
        return if (opens <= closes) minuteOfDay in opens until closes
        else minuteOfDay >= opens || minuteOfDay < closes
    }
}
