package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingStationEntity
import kotlin.random.Random

/**
 * Simulates live availability for demo stations, because there is no real
 * charging-network feed yet. Each refresh randomly decides which chargers are
 * free, in use (with an expected finish time) or out of service.
 */
object AvailabilitySimulator {

    private const val OUT_OF_SERVICE_CHANCE = 0.08
    private const val OCCUPIED_CHANCE = 0.50
    private const val MINUTE = 60_000L

    /** Returns new charger states and queue length for one station. */
    fun simulate(
        station: ChargingStationEntity,
        chargers: List<ChargerEntity>,
        now: Long,
        random: Random
    ): Pair<ChargingStationEntity, List<ChargerEntity>> {
        val updated = chargers.map { charger ->
            val roll = random.nextDouble()
            when {
                roll < OUT_OF_SERVICE_CHANCE ->
                    charger.copy(status = ChargerStatus.OUT_OF_SERVICE, occupiedUntilMillis = null)

                roll < OUT_OF_SERVICE_CHANCE + OCCUPIED_CHANCE -> {
                    // DC sessions are short (top-ups); AC sessions are long (parked)
                    val maxMinutes = if (charger.connector.isDc) 45 else 180
                    val minutesLeft = random.nextInt(5, maxMinutes + 1)
                    charger.copy(
                        status = ChargerStatus.OCCUPIED,
                        occupiedUntilMillis = now + minutesLeft * MINUTE
                    )
                }

                else -> charger.copy(status = ChargerStatus.AVAILABLE, occupiedUntilMillis = null)
            }
        }

        // People only queue when nothing is free
        val anyFree = updated.any { it.status == ChargerStatus.AVAILABLE }
        val anyWorking = updated.any { it.status != ChargerStatus.OUT_OF_SERVICE }
        val queue = if (!anyFree && anyWorking) random.nextInt(0, 4) else 0

        return station.copy(queueLength = queue, availabilityUpdatedAt = now) to updated
    }
}
