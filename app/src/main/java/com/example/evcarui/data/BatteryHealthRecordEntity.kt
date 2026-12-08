package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One battery health measurement, to track degradation over time. */
@Entity(tableName = "battery_health_records", indices = [Index(value = ["recorded_at"])])
data class BatteryHealthRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "recorded_at") val recordedAt: Long,
    /** Usable capacity as a percentage of the capacity when new. */
    @ColumnInfo(name = "state_of_health") val stateOfHealth: Double,
    @ColumnInfo(name = "capacity_kwh") val capacityKwh: Double,
    @ColumnInfo(name = "odometer_km") val odometerKm: Double,
    @ColumnInfo(name = "equivalent_cycles") val equivalentCycles: Double,
    /** True for the generated demo history; false for checks the user ran. */
    @ColumnInfo(name = "is_demo") val isDemo: Boolean
)
