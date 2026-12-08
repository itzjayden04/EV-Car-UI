package com.example.evcarui.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Database operations for saved routes. */
@Dao
interface SavedRouteDao {

    /** Most recently used first. */
    @Query("SELECT * FROM saved_routes ORDER BY last_used_at DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT COUNT(*) FROM saved_routes")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM saved_routes WHERE id = :id")
    fun observe(id: Long): Flow<SavedRouteEntity?>

    @Query("SELECT * FROM saved_routes WHERE id = :id")
    suspend fun get(id: Long): SavedRouteEntity?

    @Insert
    suspend fun insert(route: SavedRouteEntity): Long

    @Update
    suspend fun update(route: SavedRouteEntity)

    @Delete
    suspend fun delete(route: SavedRouteEntity)
}
