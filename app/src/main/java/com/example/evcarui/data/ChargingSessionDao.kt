package com.example.evcarui.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Database operations for reservations and charging sessions. */
@Dao
interface ChargingSessionDao {

    /** The session needing attention (reserved, charging or awaiting payment), if any. */
    @Query("SELECT * FROM charging_sessions WHERE status IN ('RESERVED','CHARGING','COMPLETED') ORDER BY created_at DESC LIMIT 1")
    fun observeActive(): Flow<ChargingSessionEntity?>

    @Query("SELECT * FROM charging_sessions WHERE status IN ('RESERVED','CHARGING','COMPLETED') ORDER BY created_at DESC LIMIT 1")
    suspend fun getActive(): ChargingSessionEntity?

    @Query("SELECT * FROM charging_sessions WHERE id = :id")
    fun observe(id: Long): Flow<ChargingSessionEntity?>

    @Query("SELECT * FROM charging_sessions WHERE id = :id")
    suspend fun get(id: Long): ChargingSessionEntity?

    /** Everything that is no longer reserved or charging, newest first. */
    @Query("SELECT * FROM charging_sessions WHERE status NOT IN ('RESERVED','CHARGING') ORDER BY created_at DESC")
    fun observeHistory(): Flow<List<ChargingSessionEntity>>

    @Insert
    suspend fun insert(session: ChargingSessionEntity): Long

    @Update
    suspend fun update(session: ChargingSessionEntity)
}
