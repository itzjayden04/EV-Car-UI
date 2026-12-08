package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table that stores one vehicle activity (e.g. "Vehicle locked").
 *
 * The time is stored as epoch milliseconds rather than formatted text, so records
 * sort correctly and can be displayed in any format or language.
 */
@Entity(
    tableName = "activity_logs",
    indices = [Index(value = ["timestamp_millis"])]
)
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "icon")
    val icon: String,

    @ColumnInfo(name = "activity_name")
    val activityName: String,

    @ColumnInfo(name = "activity_status")
    val activityStatus: String,

    @ColumnInfo(name = "timestamp_millis")
    val timestampMillis: Long
)
