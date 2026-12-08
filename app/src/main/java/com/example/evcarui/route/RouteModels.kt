package com.example.evcarui.route

import com.example.evcarui.charging.LatLng
import com.example.evcarui.settings.ChargingConnector

/** A start or destination: a search result, a built-in place or the user's position. */
data class Place(
    val name: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double
) {
    val position: LatLng get() = LatLng(latitude, longitude)
}

/** Where the road geometry came from. */
enum class RouteSource {
    /** Real roads from OpenStreetMap (OSRM). */
    ONLINE,

    /** Estimated over the built-in highway network because the routing service could not be reached. */
    OFFLINE_ESTIMATE
}

/** A road route: its shape and the routing service's distance and driving time. */
data class RouteGeometry(
    val points: List<LatLng>,
    val distanceKm: Double,
    val durationMinutes: Double,
    val source: RouteSource
)

/** Pit-stop preferences: charging stops offering these are preferred. */
enum class PitStopType { FOOD, HOTEL, RESTROOM }

/** What the stop optimiser minimises. */
enum class OptimiseFor {
    /** Shortest total time: driving plus charging. */
    FASTEST,

    /** As few stops as possible, then the shortest time. */
    FEWEST_STOPS,

    /** Lowest charging cost, with a small value on time so it does not wait for hours to save a few sen. */
    CHEAPEST
}

data class PlanOptions(
    val startPercent: Double,
    /** Never plan to arrive anywhere with less than this. */
    val reservePercent: Double = 10.0,
    /** DC charging slows down a lot above 80 %, so stops charge to at most this. */
    val maxChargePercent: Double = 80.0,
    /** Stations further than this from the route are ignored. */
    val corridorKm: Double = 5.0,
    val pitStops: Set<PitStopType> = emptySet(),
    val optimiseFor: OptimiseFor = OptimiseFor.FASTEST
)

/** A pit stop near a charging station, e.g. a food court or hotel. */
data class PitStop(val name: String, val type: String, val metres: Int)

/** Another charger at a stop and how long the same charge would take on it. */
data class ChargerOption(
    val label: String,
    val connector: ChargingConnector,
    val chargerKw: Double,
    val effectiveKw: Double,
    val pricePerKwh: Double,
    val minutes: Double,
    val costRm: Double
)

/** One recommended charging stop. */
data class RouteStop(
    val stationId: Long,
    val stationName: String,
    val latitude: Double,
    val longitude: Double,
    /** Road distance from the start to the point where the route passes the station. */
    val alongKm: Double,
    /** Extra driving to reach the station and get back on the route (both ways). */
    val detourKm: Double,
    val arrivePercent: Double,
    val departPercent: Double,
    val chargerLabel: String,
    val connector: ChargingConnector,
    val chargerKw: Double,
    /** Power the car actually draws at its peak on this charger. */
    val effectiveKw: Double,
    val pricePerKwh: Double,
    val chargeMinutes: Double,
    val energyKwh: Double,
    val costRm: Double,
    /** Minutes after departure when the car reaches the station. */
    val arriveAfterMinutes: Double,
    val facilities: List<String>,
    val pitStops: List<PitStop>,
    /** Other compatible chargers at this station, for the same charge. */
    val alternatives: List<ChargerOption> = emptyList()
)

enum class PlanProblem {
    /** The battery cannot reach the next charger (or the destination) above the reserve. */
    NO_REACHABLE_CHARGER,

    /** The start battery is already at or below the reserve. */
    START_BELOW_RESERVE
}

/** The planner's answer. */
data class RoutePlan(
    val geometry: RouteGeometry,
    val stops: List<RouteStop>,
    val drivingMinutes: Double,
    val chargingMinutes: Double,
    val arrivalPercent: Double,
    val chargingCostRm: Double,
    /** Distance the start battery covers before reaching the reserve. */
    val startRangeKm: Double,
    /** Null when the plan is complete; otherwise why it stops short, and where. */
    val problem: PlanProblem? = null,
    val problemAtKm: Double? = null,
    val optimisedFor: OptimiseFor = OptimiseFor.FASTEST,
    /** Weather, elevation and traffic used for the estimate; null for the simple estimate. */
    val conditions: ConditionsSummary? = null
) {
    val totalMinutes: Double get() = drivingMinutes + chargingMinutes
    val distanceKm: Double get() = geometry.distanceKm + stops.sumOf { it.detourKm }
}
