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

/** A charger near the route that the car can use, and where it is along the route. */
internal class Candidate(
    val item: StationWithChargers,
    val alongKm: Double,
    /** Road distance from the route to the station, one way. */
    val detourOneWayKm: Double,
    val charger: ChargerEntity,
    val effectiveKw: Double,
    val pitStops: List<PitStop>
) {
    val stationId: Long get() = item.station.id
}

/** A stop decided by a planning strategy: where, and the battery level to leave with. */
internal class Decision(val candidate: Candidate, val departPercent: Double)

/**
 * Plans charging stops for a route.
 *
 * [RouteOptimizer] searches for the best combination of stops for the chosen
 * [OptimiseFor]. If no combination finishes the trip, the greedy strategy below shows
 * how far the car gets: drive as far as the battery safely allows, then charge at a
 * station near the end of that reach, preferring fast chargers and wanted pit stops.
 *
 * Energy and time come from a [TripProfile], which includes weather, hills and traffic
 * when they are known, or plain consumption and the routing service's time when not.
 */
object RoutePlanner {

    /** Stations this close to the furthest reachable one compete on speed and pit stops. */
    private const val CHOICE_WINDOW_KM = 40.0
    private const val PIT_STOP_WINDOW_KM = 80.0

    /** Extra charge on greedy stops, so small consumption differences do not matter. */
    private const val ARRIVAL_BUFFER_PERCENT = 3.0

    /** Leaving the route to a station: road distance ≈ straight line × this. */
    private const val DETOUR_ROAD_FACTOR = 1.3
    internal const val DETOUR_KMH = 40.0

    private const val MAX_STOPS = 12

    fun plan(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        options: PlanOptions,
        stations: List<StationWithChargers>,
        profile: TripProfile = TripProfile.flat(geometry, vehicle)
    ): RoutePlan {
        val startRange = reachKm(profile, 0.0, (options.startPercent - options.reservePercent) / 100.0 * vehicle.batteryKwh)
        if (options.startPercent <= options.reservePercent) {
            return RoutePlan(
                geometry, emptyList(), profile.totalMinutes, 0.0, options.startPercent, 0.0,
                startRange, PlanProblem.START_BELOW_RESERVE, 0.0, options.optimiseFor, profile.summary
            )
        }

        val candidates = candidates(geometry, vehicle, options, stations)
        val optimal = RouteOptimizer.optimise(profile, vehicle, options, candidates)
        if (optimal != null) {
            return build(geometry, profile, vehicle, options, optimal, startRange, problem = null)
        }
        // No complete plan exists: show how far the greedy strategy gets, and where it stops
        val fastestPerStation = candidates.groupBy { it.stationId }.values.map { group -> group.maxBy { it.effectiveKw } }
        val greedy = greedy(profile, vehicle, options, fastestPerStation)
        return build(geometry, profile, vehicle, options, greedy, startRange, PlanProblem.NO_REACHABLE_CHARGER)
    }

    /** The 4a greedy strategy on its own, for comparison in tests. */
    internal fun planGreedy(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        options: PlanOptions,
        stations: List<StationWithChargers>,
        profile: TripProfile = TripProfile.flat(geometry, vehicle)
    ): RoutePlan {
        val startRange = reachKm(profile, 0.0, (options.startPercent - options.reservePercent) / 100.0 * vehicle.batteryKwh)
        val fastestPerStation = candidates(geometry, vehicle, options, stations)
            .groupBy { it.stationId }.values.map { group -> group.maxBy { it.effectiveKw } }
        val decisions = greedy(profile, vehicle, options, fastestPerStation)
        val complete = build(geometry, profile, vehicle, options, decisions, startRange, problem = null)
        return if (complete.arrivalPercent >= options.reservePercent - 1e-9) complete
        else build(geometry, profile, vehicle, options, decisions, startRange, PlanProblem.NO_REACHABLE_CHARGER)
    }

    /** The greedy decisions, up to the point where no charger is reachable. */
    private fun greedy(
        profile: TripProfile,
        vehicle: VehicleModel,
        options: PlanOptions,
        candidates: List<Candidate>
    ): List<Decision> {
        val percentPerKwh = 100.0 / vehicle.batteryKwh
        val total = profile.totalKm
        val decisions = ArrayList<Decision>()
        var position = 0.0
        var battery = options.startPercent
        while (battery - profile.kwhBetween(position, total) * percentPerKwh < options.reservePercent) {
            val reachable = candidates.filter {
                it.alongKm > position + 0.01 &&
                    battery - legKwh(profile, position, it) * percentPerKwh >= options.reservePercent
            }
            if (reachable.isEmpty() || decisions.size >= MAX_STOPS) break
            val chosen = choose(reachable, options)
            val arrive = battery - legKwh(profile, position, chosen) * percentPerKwh
            val neededToFinish =
                (profile.kwhBetween(chosen.alongKm, total) + chosen.detourOneWayKm * profile.baseKwhPerKm) *
                    percentPerKwh + options.reservePercent
            val target = when {
                neededToFinish + ARRIVAL_BUFFER_PERCENT >= options.maxChargePercent -> options.maxChargePercent
                else -> roundUpTo5(neededToFinish + ARRIVAL_BUFFER_PERCENT)
            }.coerceAtMost(100.0).let { max(it, min(arrive + 5.0, 100.0)) }
            decisions.add(Decision(chosen, target))
            battery = target - chosen.detourOneWayKm * profile.baseKwhPerKm * percentPerKwh
            position = chosen.alongKm
        }
        return decisions
    }

    /** Energy from [fromKm] on the route to [to]'s station, including leaving the route. */
    private fun legKwh(profile: TripProfile, fromKm: Double, to: Candidate): Double =
        profile.kwhBetween(fromKm, to.alongKm) + to.detourOneWayKm * profile.baseKwhPerKm

    /** Turns decisions into stops with exact battery levels, times and costs. */
    private fun build(
        geometry: RouteGeometry,
        profile: TripProfile,
        vehicle: VehicleModel,
        options: PlanOptions,
        decisions: List<Decision>,
        startRange: Double,
        problem: PlanProblem?
    ): RoutePlan {
        val percentPerKwh = 100.0 / vehicle.batteryKwh
        val stops = ArrayList<RouteStop>()
        var position = 0.0
        var battery = options.startPercent
        var chargingMinutes = 0.0
        var detourMinutes = 0.0

        for (decision in decisions) {
            val chosen = decision.candidate
            val arrive = battery - legKwh(profile, position, chosen) * percentPerKwh
            val target = max(decision.departPercent, arrive)
            val isDc = chosen.charger.connector.isDc
            val charge = ChargingSimulator.charge(vehicle, arrive, target, chosen.charger.powerKw, isDc)
            val cost = PaymentCalculator.calculate(charge.energyKwh, chosen.charger.pricePerKwh, wasReserved = false)
            val oneWayMinutes = chosen.detourOneWayKm / DETOUR_KMH * 60.0
            stops.add(
                RouteStop(
                    stationId = chosen.stationId,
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
                    arriveAfterMinutes = profile.minutesAt(chosen.alongKm) + detourMinutes + oneWayMinutes + chargingMinutes,
                    facilities = chosen.item.station.facilities,
                    pitStops = chosen.pitStops,
                    alternatives = alternatives(chosen, vehicle, arrive, target)
                )
            )
            chargingMinutes += charge.elapsedMinutes
            detourMinutes += oneWayMinutes * 2
            battery = target - chosen.detourOneWayKm * profile.baseKwhPerKm * percentPerKwh
            position = chosen.alongKm
        }

        val arrival = battery - profile.kwhBetween(position, profile.totalKm) * percentPerKwh
        val problemAt = if (problem != null) {
            reachKm(profile, position, (battery - options.reservePercent) / percentPerKwh)
        } else {
            null
        }
        return RoutePlan(
            geometry = geometry,
            stops = stops,
            drivingMinutes = profile.totalMinutes + detourMinutes,
            chargingMinutes = chargingMinutes,
            arrivalPercent = arrival,
            chargingCostRm = stops.sumOf { it.costRm },
            startRangeKm = startRange,
            problem = problem,
            problemAtKm = problemAt,
            optimisedFor = options.optimiseFor,
            conditions = profile.summary
        )
    }

    /** Other usable chargers at the stop's station, with the time and cost of the same charge. */
    private fun alternatives(chosen: Candidate, vehicle: VehicleModel, arrive: Double, target: Double): List<ChargerOption> =
        usableChargers(chosen.item, vehicle)
            .filter { it.connector != chosen.charger.connector || it.powerKw != chosen.charger.powerKw }
            .distinctBy { it.connector to it.powerKw }
            .map { charger ->
                val charge = ChargingSimulator.charge(vehicle, arrive, target, charger.powerKw, charger.connector.isDc)
                ChargerOption(
                    label = charger.label,
                    connector = charger.connector,
                    chargerKw = charger.powerKw,
                    effectiveKw = effectiveKw(charger, vehicle),
                    pricePerKwh = charger.pricePerKwh,
                    minutes = charge.elapsedMinutes,
                    costRm = PaymentCalculator.calculate(charge.energyKwh, charger.pricePerKwh, false).total
                )
            }
            .sortedBy { it.minutes }

    /** Kilometre mark where [availableKwh] runs out, driving from [fromKm]. */
    private fun reachKm(profile: TripProfile, fromKm: Double, availableKwh: Double): Double {
        if (availableKwh <= 0) return fromKm
        val goal = profile.kwhAt(fromKm) + availableKwh
        if (profile.totalKwh <= goal) {
            // Beyond the destination: extend at the base consumption
            return profile.totalKm + (goal - profile.totalKwh) / profile.baseKwhPerKm
        }
        var low = fromKm
        var high = profile.totalKm
        repeat(50) {
            val mid = (low + high) / 2
            if (profile.kwhAt(mid) < goal) low = mid else high = mid
        }
        return low
    }

    private fun usableChargers(item: StationWithChargers, vehicle: VehicleModel): List<ChargerEntity> =
        item.chargers.filter { it.connector in vehicle.connectors && it.status != ChargerStatus.OUT_OF_SERVICE }

    /**
     * Chargers near the route that the car can use: one candidate for each kind of
     * charger (connector, power, price) at each station, so the optimiser can choose,
     * for example, a cheaper slower charger when optimising for cost.
     */
    internal fun candidates(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        options: PlanOptions,
        stations: List<StationWithChargers>
    ): List<Candidate> {
        val projection = RouteProjection(geometry)
        return stations.flatMap { item ->
            val usable = usableChargers(item, vehicle)
            if (usable.isEmpty()) return@flatMap emptyList()
            val p = projection.project(com.example.evcarui.charging.LatLng(item.station.latitude, item.station.longitude))
            if (p.offsetKm > options.corridorKm) return@flatMap emptyList()
            val pitStops = PitStops.parse(item.station.nearbyPlaces)
            usable.distinctBy { Triple(it.connector, it.powerKw, it.pricePerKwh) }.map { charger ->
                Candidate(item, p.alongKm, p.offsetKm * DETOUR_ROAD_FACTOR, charger, effectiveKw(charger, vehicle), pitStops)
            }
        }.sortedBy { it.alongKm }
    }

    internal fun effectiveKw(charger: ChargerEntity, vehicle: VehicleModel): Double =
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
