package com.example.evcarui.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Database operations for charging stations and their chargers. */
@Dao
interface ChargingStationDao {

    /** All stations with their chargers; re-emits whenever either table changes. */
    @Transaction
    @Query("SELECT * FROM charging_stations ORDER BY name")
    fun observeAll(): Flow<List<StationWithChargers>>

    /** One station with its chargers, or null if it does not exist. */
    @Transaction
    @Query("SELECT * FROM charging_stations WHERE id = :stationId")
    fun observeStation(stationId: Long): Flow<StationWithChargers?>

    @Transaction
    @Query("SELECT * FROM charging_stations")
    suspend fun getAll(): List<StationWithChargers>

    @Query("SELECT * FROM chargers WHERE id = :chargerId")
    suspend fun getCharger(chargerId: Long): ChargerEntity?

    @Query("SELECT * FROM charging_stations WHERE id = :stationId")
    suspend fun getStation(stationId: Long): ChargingStationEntity?

    @Query("SELECT COUNT(*) FROM charging_stations")
    suspend fun countStations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStations(stations: List<ChargingStationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChargers(chargers: List<ChargerEntity>)

    @Update
    suspend fun updateStations(stations: List<ChargingStationEntity>)

    @Update
    suspend fun updateChargers(chargers: List<ChargerEntity>)
}
