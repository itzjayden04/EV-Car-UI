package com.example.evcarui.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Database queries for the activity_logs table. */
@Dao
interface ActivityLogDao {

    /**
     * Newest first. Records created in the same millisecond (or migrated legacy
     * records that only had minute precision) fall back to insertion order.
     * The Flow re-emits automatically whenever the table changes.
     */
    @Query("SELECT * FROM activity_logs ORDER BY timestamp_millis DESC, id DESC")
    fun observeAll(): Flow<List<ActivityLogEntity>>

    @Insert
    suspend fun insert(log: ActivityLogEntity): Long

    @Insert
    suspend fun insertAll(logs: List<ActivityLogEntity>)

    /** Deletes every record and returns how many were removed. */
    @Query("DELETE FROM activity_logs")
    suspend fun deleteAll(): Int

    @Query("SELECT COUNT(*) FROM activity_logs")
    suspend fun count(): Int
}
