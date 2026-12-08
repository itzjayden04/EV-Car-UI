package com.example.evcarui.route

import com.example.evcarui.charging.ChargingSimulator
import com.example.evcarui.charging.PaymentCalculator
import com.example.evcarui.charging.isDc
import com.example.evcarui.vehicle.VehicleModel
import java.util.PriorityQueue
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Finds the best set of charging stops, and how much to charge at each.
 *
 * This is a shortest-path search (Dijkstra) over states "at this charger with this
 * battery level". From each state the car can drive to any later charger or to the
 * destination, leaving with any battery level from "just enough" up to the 80 % cap
 * (in 5 % steps). The cost of a move depends on [OptimiseFor]:
 *
 *   cost = time weight × (driving + charging minutes)
 *        + money weight × charging cost (RM, with SST)
 *        + a fixed cost per stop (parking, plugging in, paying)
 *        + a penalty per wanted pit stop (food, hotel, restroom) the station lacks
 *
 * Unlike the greedy strategy this can, for example, charge more at a fast charger
 * so that a later slow one only needs a top-up, or skip a station to save a stop.
 * Battery levels are tracked to 0.5 % and always rounded down, so the plan is never
 * more optimistic than the energy estimate.
 */
internal object RouteOptimizer {

    private const val STEPS_PER_PERCENT = 2
    private const val LEVELS = 100 * STEPS_PER_PERCENT + 1

    /** Leave each charger with this much more than strictly needed for the next leg. */
    const val MARGIN_PERCENT = 2.0
    private const val LEVEL_STEP_PERCENT = 5

    private class Weights(val perMinute: Double, val perRm: Double, val perStop: Double, val perMissingPitStop: Double)

    private fun weights(mode: OptimiseFor) = when (mode) {
        OptimiseFor.FASTEST -> Weights(perMinute = 1.0, perRm = 0.0, perStop = 5.0, perMissingPitStop = 15.0)
        OptimiseFor.FEWEST_STOPS -> Weights(perMinute = 1.0, perRm = 0.0, perStop = 600.0, perMissingPitStop = 15.0)
        // Time valued at RM 6 an hour, so a long slow charge only wins when it saves real money
        OptimiseFor.CHEAPEST -> Weights(perMinute = 0.1, perRm = 1.0, perStop = 0.5, perMissingPitStop = 1.5)
    }

    /** The best decisions, or null if no combination of chargers reaches the destination. */
    fun optimise(
        profile: TripProfile,
        vehicle: VehicleModel,
        options: PlanOptions,
        candidates: List<Candidate>
    ): List<Decision>? {
        val w = weights(options.optimiseFor)
        val n = candidates.size
        val destination = n + 1
        val nodeCount = n + 2
        val percentPerKwh = 100.0 / vehicle.batteryKwh
        val along = DoubleArray(nodeCount) { k ->
            when (k) {
                0 -> 0.0
                destination -> profile.totalKm
                else -> candidates[k - 1].alongKm
            }
        }
        val detour = DoubleArray(nodeCount) { k -> if (k in 1..n) candidates[k - 1].detourOneWayKm else 0.0 }
        val chargeTable = Array(n) { minutesTable(candidates[it], vehicle) }
        val missingPitStops = IntArray(n) { k ->
            val c = candidates[k]
            options.pitStops.count { !PitStops.offers(c.item.station.facilities, c.pitStops, it) }
        }
        val maxCharge = options.maxChargePercent
        val reserve = options.reservePercent

        fun legPercent(i: Int, j: Int) =
            (profile.kwhBetween(along[i], along[j]) + (detour[i] + detour[j]) * profile.baseKwhPerKm) * percentPerKwh

        fun legMinutes(i: Int, j: Int) =
            profile.minutesBetween(along[i], along[j]) + (detour[i] + detour[j]) / RoutePlanner.DETOUR_KMH * 60.0

        val best = DoubleArray(nodeCount * LEVELS) { Double.POSITIVE_INFINITY }
        val previous = IntArray(nodeCount * LEVELS) { -1 }
        val departLevel = IntArray(nodeCount * LEVELS)
        val queue = PriorityQueue<Pair<Double, Int>>(compareBy { it.first })

        fun relax(state: Int, cost: Double, from: Int, depart: Int) {
            if (cost < best[state] - 1e-9) {
                best[state] = cost
                previous[state] = from
                departLevel[state] = depart
                queue.add(cost to state)
            }
        }

        // From the start the car leaves with its current battery and cannot charge
        for (j in 1..destination) {
            val arrival = options.startPercent - legPercent(0, j)
            if (arrival < reserve) continue
            relax(j * LEVELS + toLevel(arrival), w.perMinute * legMinutes(0, j), from = START, depart = -1)
        }

        while (queue.isNotEmpty()) {
            val (cost, state) = queue.poll()!!
            if (cost > best[state]) continue
            val node = state / LEVELS
            if (node == destination) return reconstruct(state, candidates, previous, departLevel)
            val k = node - 1
            val arrivalPercent = (state % LEVELS).toDouble() / STEPS_PER_PERCENT
            val candidate = candidates[k]
            val table = chargeTable[k]

            for (j in node + 1..destination) {
                // Chargers are sorted along the route, so once the road alone is out of reach, stop
                if (profile.kwhBetween(along[node], along[j]) * percentPerKwh + reserve > maxCharge) break
                val leg = legPercent(node, j)
                val required = leg + reserve + MARGIN_PERCENT
                val lowest = ceil(maxOf(required, arrivalPercent + 1.0)).toInt()
                if (lowest > maxCharge) continue
                val driving = legMinutes(node, j)
                for (depart in departOptions(lowest, maxCharge.toInt())) {
                    val chargeMinutes = table[depart * STEPS_PER_PERCENT] - table[(arrivalPercent * STEPS_PER_PERCENT).toInt()]
                    val energyKwh = (depart - arrivalPercent) / percentPerKwh
                    val rm = energyKwh * candidate.charger.pricePerKwh * (1 + PaymentCalculator.SST_RATE)
                    val moveCost = w.perMinute * (driving + chargeMinutes) + w.perRm * rm + w.perStop +
                        w.perMissingPitStop * missingPitStops[k]
                    relax(j * LEVELS + toLevel(depart - leg), cost + moveCost, from = state, depart = depart)
                }
            }
        }
        return null
    }

    private const val START = -2

    /** "Just enough", then every 5 % step above it, up to the cap. */
    private fun departOptions(lowest: Int, cap: Int): List<Int> {
        val levels = ArrayList<Int>()
        levels.add(lowest)
        var next = (lowest / LEVEL_STEP_PERCENT + 1) * LEVEL_STEP_PERCENT
        while (next < cap) {
            levels.add(next)
            next += LEVEL_STEP_PERCENT
        }
        if (cap > lowest) levels.add(cap)
        return levels
    }

    /** Battery percent → grid index, rounded down (never optimistic). */
    private fun toLevel(percent: Double): Int =
        floor(percent.coerceIn(0.0, 100.0) * STEPS_PER_PERCENT + 1e-9).toInt().coerceIn(0, LEVELS - 1)

    private fun reconstruct(
        end: Int,
        candidates: List<Candidate>,
        previous: IntArray,
        departLevel: IntArray
    ): List<Decision> {
        val decisions = ArrayList<Decision>()
        var state = end
        while (previous[state] != START) {
            val from = previous[state]
            val node = from / LEVELS
            decisions.add(Decision(candidates[node - 1], departLevel[state].toDouble()))
            state = from
        }
        return decisions.reversed()
    }

    /**
     * Minutes to charge from 0 % to each grid level on this charger, using the same
     * charging curve as the charging sessions. Time between two levels is a difference.
     */
    private fun minutesTable(candidate: Candidate, vehicle: VehicleModel): DoubleArray {
        val table = DoubleArray(LEVELS)
        val stepKwh = vehicle.batteryKwh / 100.0 / STEPS_PER_PERCENT
        val isDc = candidate.charger.connector.isDc
        for (level in 1 until LEVELS) {
            val soc = (level - 0.5) / STEPS_PER_PERCENT
            val power = ChargingSimulator.powerKw(soc, candidate.charger.powerKw, isDc, vehicle.maxAcKw, vehicle.maxDcKw)
            table[level] = table[level - 1] + stepKwh / power * 60.0
        }
        return table
    }
}
