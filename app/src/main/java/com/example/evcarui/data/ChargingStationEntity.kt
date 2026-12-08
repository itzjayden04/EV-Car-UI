package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A charging location. Its individual plugs are stored in [ChargerEntity].
 *
 * All station data in this version is demonstration data (see DemoStations).
 */
@Entity(tableName = "charging_stations")
data class ChargingStationEntity(
    @PrimaryKey
    val id: Long,

    val name: String,

    @ColumnInfo(name = "operator_name")
    val operatorName: String,

    val address: String,

    val latitude: Double,

    val longitude: Double,

    /** Opening time in minutes after midnight; null together with [closesAtMinute] means 24 hours. */
    @ColumnInfo(name = "opens_at_minute")
    val opensAtMinute: Int?,

    @ColumnInfo(name = "closes_at_minute")
    val closesAtMinute: Int?,

    /** On-site facilities, e.g. "Restroom", "Café". */
    val facilities: List<String>,

    /** Nearby places, each stored as "Name|Type|metres", e.g. "Restoran Selera|Restaurant|120". */
    @ColumnInfo(name = "nearby_places")
    val nearbyPlaces: List<String>,

    /** Vehicles waiting for a charger (simulated). */
    @ColumnInfo(name = "queue_length")
    val queueLength: Int,

    /** When availability was last refreshed (epoch millis). */
    @ColumnInfo(name = "availability_updated_at")
    val availabilityUpdatedAt: Long
)
