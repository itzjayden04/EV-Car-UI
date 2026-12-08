package com.example.evcarui.route

import com.example.evcarui.charging.ChargerStatus
import com.example.evcarui.charging.ChargingSimulator
import com.example.evcarui.charging.PaymentCalculator
import com.example.evcarui.charging.isDc
import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.StationWithChargers
import com.example.evcarui.vehicle.VehicleModel
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Plans charging stops for a route.
 *
 * Greedy, like most EV planners: drive as far as the battery safely allows, then charge at
 * a station near the end of that reach. Among stations in the last [CHOICE_WINDOW_KM] of
 * reach, faster chargers are preferred. When the user wants pit stops (food, hotel,
 * restroom), the window widens to [PIT_STOP_WINDOW_KM] and matching stations win.
 * Each stop charges only as much as needed to finish the trip, up to
 * [PlanOptions.maxChargePercent], plus a small buffer.
 */
object RoutePlanner {

    /** Stations this close to the furthest reachable one compete on speed and pit stops. */
    private const val CHOICE_WINDOW_KM = 40.0
    private const val PIT_STOP_WINDOW_KM = 80.0

    /** Extra charge on the last stop, so small consumption differences do not matter. */
    private const val ARRIVAL_BUFFER_PERCENT = 3.0

    /** Leaving the route to a station: road distance ≈ straight line × this. */
    private const val DETOUR_ROAD_FACTOR = 1.3
    private const val DETOUR_KMH = 40.0

    private const val MAX_STOPS = 12

    private class Candidate(
        val item: StationWithChargers,
        val alongKm: Double,
        /** Road distance from the route to the station, one way. */
        val detourOneWayKm: Double,
        val charger: ChargerEntity,
        val effectiveKw: Double,
        val pitStops: List<PitStop>
    )

    fun plan(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        options: PlanOptions,
        stations: List<StationWithChargers>
    ): RoutePlan {
        val percentPerKm = vehicle.percentPerKm
        val total = geometry.distanceKm
        val startRange = max(0.0, (options.startPercent - options.reservePercent) / percentPerKm)

        if (options.startPercent <= options.reservePercent) {
            return RoutePlan(
                geometry, emptyList(), geometry.durationMinutes, 0.0, options.startPercent, 0.0,
                startRange, PlanProblem.START_BELOW_RESERVE, 0.0
            )
        }

        val candidates = candidates(geometry, vehicle, options, stations)
        val stops = ArrayList<RouteStop>()
        var position = 0.0
        var battery = options.startPercent
        var chargingMinutes = 0.0
        var detourMinutes = 0.0
        var problem: PlanProblem? = null

        while (battery - (total - position) * percentPerKm < options.reservePercent) {
            val reachable = candidates.filter {
                it.alongKm > position + 0.01 &&
                    battery - (it.alongKm - position + it.detourOneWayKm) * percentPerKm >= options.reservePercent
            }
            if (reachable.isEmpty() || stops.size >= MAX_STOPS) {
                problem = PlanProblem.NO_REACHABLE_CHARGER
                break
            }
            val chosen = choose(reachable, options)

            val arrive = battery - (chosen.alongKm - position + chosen.detourOneWayKm) * percentPerKm
            val neededToFinish =
                (total - chosen.alongKm + chosen.detourOneWayKm) * percentPerKm + options.reservePercent
            val target = when {
                neededToFinish + ARRIVAL_BUFFER_PERCENT >= options.maxChargePercent -> options.maxChargePercent
                else -> roundUpTo5(neededToFinish + ARRIVAL_BUFFER_PERCENT)
            }.coerceAtMost(100.0).let { max(it, min(arrive + 5.0, 100.0)) }

            val charge = ChargingSimulator.charge(
                vehicle, arrive, target, chosen.charger.powerKw, chosen.charger.connector.isDc
            )
            val cost = PaymentCalculator.calculate(charge.energyKwh, chosen.charger.pricePerKwh, wasReserved = false)
            val driveSoFar = drivingMinutesTo(geometry, chosen.alongKm) + detourMinutes +
                chosen.detourOneWayKm / DETOUR_KMH * 60.0

            stops.add(
                RouteStop(
                    stationId = chosen.item.station.id,
                    stationName = chosen.item.station.name,
                    latitude = chosen.item.station.latitude,
                    longitude = chosen.item.station.longitude,
                    alongKm = chosen.alongKm,
                    detourKm = chosen.detourOneWayKm * 2,
                    arrivePercent = arrive,
                    departPercent = target,
                    chargerLabel = chosen.charger.label,
                    connector = chosen.charger.connector,
                    chargerKw = chosen.charger.powerKw,
                    effectiveKw = chosen.effectiveKw,
                    pricePerKwh = chosen.charger.pricePerKwh,
                    chargeMinutes = charge.elapsedMinutes,
                    energyKwh = charge.energyKwh,
                    costRm = cost.total,
                    arriveAfterMinutes = driveSoFar + chargingMinutes,
                    facilities = chosen.item.station.facilities,
                    pitStops = chosen.pitStops
                )
            )
            chargingMinutes += charge.elapsedMinutes
            detourMinutes += chosen.detourOneWayKm * 2 / DETOUR_KMH * 60.0
            battery = target - chosen.detourOneWayKm * percentPerKm
            position = chosen.alongKm
        }

        val arrival = battery - (total - position) * percentPerKm
        return RoutePlan(
            geometry = geometry,
            stops = stops,
            drivingMinutes = geometry.durationMinutes + detourMinutes,
            chargingMinutes = chargingMinutes,
            arrivalPercent = arrival,
            chargingCostRm = stops.sumOf { it.costRm },
            startRangeKm = startRange,
            problem = problem,
            problemAtKm = if (problem != null) position + max(0.0, (battery - options.reservePercent) / percentPerKm) else null
        )
    }

    /** Stations near the route that have a working charger this car can use. */
    private fun candidates(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        options: PlanOptions,
        stations: List<StationWithChargers>
    ): List<Candidate> {
        val projection = RouteProjection(geometry)
        return stations.mapNotNull { item ->
            val usable = item.chargers.filter {
                it.connector in vehicle.connectors && it.status != ChargerStatus.OUT_OF_SERVICE
            }
            val best = usable.maxByOrNull { effectiveKw(it, vehicle) } ?: return@mapNotNull null
            val p = projection.project(com.example.evcarui.charging.LatLng(item.station.latitude, item.station.longitude))
            if (p.offsetKm > options.corridorKm) return@mapNotNull null
            Candidate(
                item, p.alongKm, p.offsetKm * DETOUR_ROAD_FACTOR, best, effectiveKw(best, vehicle),
                PitStops.parse(item.station.nearbyPlaces)
            )
        }
    }

    private fun effectiveKw(charger: ChargerEntity, vehicle: VehicleModel): Double =
        min(charger.powerKw, if (charger.connector.isDc) vehicle.maxDcKw else vehicle.maxAcKw)

    /**
     * Prefers distance covered, then charging speed, then wanted pit stops.
     * Slow AC-only stations are used only when no DC charger is within reach.
     */
    private fun choose(allReachable: List<Candidate>, options: PlanOptions): Candidate {
        val dc = allReachable.filter { it.charger.connector.isDc }
        val reachable = dc.ifEmpty { allReachable }
        val furthest = reachable.maxOf { it.alongKm }
        val windowKm = if (options.pitStops.isEmpty()) CHOICE_WINDOW_KM else PIT_STOP_WINDOW_KM
        val window = reachable.filter { it.alongKm >= furthest - windowKm }
        return window.maxBy { c ->
            val progress = 1.0 - (furthest - c.alongKm) / windowKm
            val speed = min(c.effectiveKw, 150.0) / 150.0
            val pitStops = options.pitStops.count { PitStops.offers(c.item.station.facilities, c.pitStops, it) }
            progress + speed + 2.0 * pitStops - c.detourOneWayKm / 10.0
        }
    }

    /** Driving time to [alongKm], assuming an even speed along the route. */
    private fun drivingMinutesTo(geometry: RouteGeometry, alongKm: Double): Double =
        if (geometry.distanceKm <= 0) 0.0 else geometry.durationMinutes * alongKm / geometry.distanceKm

    private fun roundUpTo5(percent: Double): Double = ceil(percent / 5.0) * 5.0
}

/** Reads the "Name|Type|metres" nearby-place entries stored with each station. */
object PitStops {

    fun parse(encoded: List<String>): List<PitStop> = encoded.mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size < 3) null else PitStop(parts[0], parts[1], parts[2].toIntOrNull() ?: 0)
    }

    fun offers(facilities: List<String>, places: List<PitStop>, type: PitStopType): Boolean = when (type) {
        PitStopType.FOOD -> places.any { it.type in FOOD_TYPES } || facilities.any { it in FOOD_TYPES }
        PitStopType.HOTEL -> places.any { it.type == "Hotel" }
        PitStopType.RESTROOM -> "Restroom" in facilities
    }

    val FOOD_TYPES = setOf("Restaurant", "Café", "Food court")
}
