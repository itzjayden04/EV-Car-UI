package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.evcarui.charging.ChargerStatus
import com.example.evcarui.settings.ChargingConnector

/** One charger (plug / bay) at a [ChargingStationEntity]. */
@Entity(
    tableName = "chargers",
    foreignKeys = [
        ForeignKey(
            entity = ChargingStationEntity::class,
            parentColumns = ["id"],
            childColumns = ["station_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["station_id"])]
)
data class ChargerEntity(
    @PrimaryKey
    val id: Long,

    @ColumnInfo(name = "station_id")
    val stationId: Long,

    /** Display label, e.g. "Bay 1". */
    val label: String,

    val connector: ChargingConnector,

    @ColumnInfo(name = "power_kw")
    val powerKw: Double,

    /** Price in RM per kWh. */
    @ColumnInfo(name = "price_per_kwh")
    val pricePerKwh: Double,

    val status: ChargerStatus,

    /** Expected time the current session ends (only when OCCUPIED). */
    @ColumnInfo(name = "occupied_until_millis")
    val occupiedUntilMillis: Long?
)
