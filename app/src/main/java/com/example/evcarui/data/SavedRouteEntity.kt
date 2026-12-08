package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A trip the user saved from the route result, to plan again later.
 *
 * The inputs (places, car, battery, preferences) are what is replayed. The last plan's
 * headline numbers are kept only to show in the list; opening a saved route always
 * plans it again with the latest weather, traffic and charger availability.
 */
@Entity(tableName = "saved_routes", indices = [Index(value = ["last_used_at"])])
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val name: String,

    // --- Start: a fixed place, or the user's position each time it is planned ---
    @ColumnInfo(name = "from_current_location") val fromCurrentLocation: Boolean,
    @ColumnInfo(name = "from_name") val fromName: String,
    @ColumnInfo(name = "from_detail") val fromDetail: String,
    @ColumnInfo(name = "from_latitude") val fromLatitude: Double,
    @ColumnInfo(name = "from_longitude") val fromLongitude: Double,

    // --- Destination ---
    @ColumnInfo(name = "to_name") val toName: String,
    @ColumnInfo(name = "to_detail") val toDetail: String,
    @ColumnInfo(name = "to_latitude") val toLatitude: Double,
    @ColumnInfo(name = "to_longitude") val toLongitude: Double,

    // --- Planner choices ---
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    @ColumnInfo(name = "battery_percent") val batteryPercent: Int,
    @ColumnInfo(name = "reserve_percent") val reservePercent: Int,
    /** Comma-separated [com.example.evcarui.route.PitStopType] names. */
    @ColumnInfo(name = "pit_stops") val pitStops: String,
    /** [com.example.evcarui.route.OptimiseFor] name. */
    @ColumnInfo(name = "optimise_for") val optimiseFor: String,

    // --- Last plan, for the list ---
    @ColumnInfo(name = "distance_km") val distanceKm: Double,
    /** Null when the last plan could not reach the destination. */
    @ColumnInfo(name = "total_minutes") val totalMinutes: Double?,
    @ColumnInfo(name = "stop_count") val stopCount: Int,
    @ColumnInfo(name = "charging_cost_rm") val chargingCostRm: Double,

    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long
)
