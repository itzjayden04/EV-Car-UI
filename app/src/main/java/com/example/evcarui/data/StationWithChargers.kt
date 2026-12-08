package com.example.evcarui.data

import androidx.room.Embedded
import androidx.room.Relation

/** A station together with all of its chargers, loaded by Room in one query. */
data class StationWithChargers(
    @Embedded
    val station: ChargingStationEntity,

    @Relation(parentColumn = "id", entityColumn = "station_id")
    val chargers: List<ChargerEntity>
)
