package com.example.evcarui.charging

import android.content.Context
import androidx.room.withTransaction
import com.example.evcarui.data.EVCarDatabase
import com.example.evcarui.data.StationWithChargers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * Single access point for charging-station data.
 *
 * On first use it fills the database with [DemoStations] and simulates their
 * availability. Availability is re-simulated when the user refreshes, or
 * automatically when it is older than [STALE_AFTER_MILLIS].
 */
object ChargingRepository {

    const val STALE_AFTER_MILLIS = 15 * 60_000L

    private val seedMutex = Mutex()

    @Volatile
    private var seedChecked = false

    /** All stations with chargers; updates automatically when availability changes. */
    fun observeStations(context: Context): Flow<List<StationWithChargers>> = flow {
        ensureSeeded(context)
        emitAll(EVCarDatabase.getInstance(context).chargingStationDao().observeAll())
    }

    /** One station with chargers (null if the id is unknown). */
    fun observeStation(context: Context, stationId: Long): Flow<StationWithChargers?> = flow {
        ensureSeeded(context)
        emitAll(EVCarDatabase.getInstance(context).chargingStationDao().observeStation(stationId))
    }

    /** Simulates fresh availability for every station. */
    suspend fun refreshAvailability(
        context: Context,
        now: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ) {
        ensureSeeded(context)
        val database = EVCarDatabase.getInstance(context)
        val dao = database.chargingStationDao()
        // The user's own reserved / in-use charger must stay taken
        val locked = ChargingSessionRepository.lockedCharger(context)
        database.withTransaction {
            val simulated = dao.getAll().map { item ->
                AvailabilitySimulator.simulate(item.station, item.chargers, now, random)
            }
            dao.updateStations(simulated.map { it.first })
            dao.updateChargers(simulated.flatMap { it.second }.map { charger ->
                if (locked != null && charger.id == locked.first) {
                    charger.copy(status = ChargerStatus.OCCUPIED, occupiedUntilMillis = locked.second)
                } else {
                    charger
                }
            })
        }
    }

    /** Refreshes availability only if the last refresh is older than [STALE_AFTER_MILLIS]. */
    suspend fun refreshIfStale(context: Context, now: Long = System.currentTimeMillis()) {
        ensureSeeded(context)
        val stations = EVCarDatabase.getInstance(context).chargingStationDao().getAll()
        val oldest = stations.minOfOrNull { it.station.availabilityUpdatedAt } ?: return
        if (now - oldest >= STALE_AFTER_MILLIS) refreshAvailability(context, now)
    }

    /** Inserts the demo stations the first time the app needs them. */
    private suspend fun ensureSeeded(context: Context) {
        if (seedChecked) return
        seedMutex.withLock {
            if (seedChecked) return
            val database = EVCarDatabase.getInstance(context)
            val dao = database.chargingStationDao()
            if (dao.countStations() == 0) {
                val now = System.currentTimeMillis()
                val random = Random.Default
                val stations = DemoStations.stations(now)
                val chargersByStation = DemoStations.chargers().groupBy { it.stationId }
                val simulated = stations.map { station ->
                    AvailabilitySimulator.simulate(
                        station, chargersByStation[station.id].orEmpty(), now, random
                    )
                }
                database.withTransaction {
                    dao.insertStations(simulated.map { it.first })
                    dao.insertChargers(simulated.flatMap { it.second })
                }
            }
            seedChecked = true
        }
    }
}
